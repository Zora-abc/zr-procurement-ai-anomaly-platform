package com.zr.procurement.service;

import com.alibaba.excel.EasyExcel;
import com.alibaba.excel.context.AnalysisContext;
import com.alibaba.excel.event.AnalysisEventListener;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.zr.procurement.common.ErrorCode;
import com.zr.procurement.common.ZrBizException;
import com.zr.procurement.config.ZrProperties;
import com.zr.procurement.dto.ImportErrorRow;
import com.zr.procurement.dto.ImportResultDTO;
import com.zr.procurement.dto.ImportRow;
import com.zr.procurement.entity.*;
import com.zr.procurement.mapper.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.File;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * zr · 数据导入与异常自动生成服务（EasyExcel 流式解析 + 幂等 + 事务）
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class ZrImportService {

    private final ProductMapper productMapper;
    private final ProductOpLogMapper opLogMapper;
    private final AnomalyRecordMapper anomalyMapper;
    private final AnomalyStatusLogMapper statusLogMapper;
    private final ImportBatchMapper batchMapper;
    private final ZrProperties props;

    private static final DateTimeFormatter DTF = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final Set<String> VALID_TYPES = Set.of("CREATE", "UPDATE", "DELETE");
    private static final Set<String> VALID_RESULTS = Set.of("SUCCESS", "FAILED");

    /** 下载标准导入模板 */
    public void writeTemplate(java.io.OutputStream out) {
        EasyExcel.write(out, ImportRow.class).sheet("采购商品操作明细-zr").doWrite(Collections.emptyList());
    }

    @Transactional(rollbackFor = Exception.class)
    public ImportResultDTO upload(MultipartFile file, String operator) {
        String original = file.getOriginalFilename() == null ? "upload.xlsx" : file.getOriginalFilename();
        String lower = original.toLowerCase();
        if (!lower.endsWith(".xlsx") && !lower.endsWith(".xls") && !lower.endsWith(".csv")) {
            throw new ZrBizException(ErrorCode.FILE_PARSE_ERROR, "仅支持 .xlsx / .xls / .csv 文件");
        }
        String batchNo = "BATCH-" + new java.text.SimpleDateFormat("yyyyMMddHHmmss").format(new Date())
                + "-" + UUID.randomUUID().toString().substring(0, 4).toUpperCase();

        List<ImportRow> rows = new ArrayList<>();
        List<ImportErrorRow> errors = new ArrayList<>();
        try {
            if (lower.endsWith(".csv")) {
                rows.addAll(readCsv(file.getInputStream()));
            } else {
                EasyExcel.read(file.getInputStream(), ImportRow.class, new AnalysisEventListener<ImportRow>() {
                    @Override
                    public void invoke(ImportRow data, AnalysisContext ctx) {
                        rows.add(data);
                    }
                    @Override
                    public void doAfterAllAnalysed(AnalysisContext ctx) {}
                }).sheet().doRead();
            }
        } catch (Exception e) {
            log.error("[zr] 文件解析失败", e);
            throw new ZrBizException(ErrorCode.FILE_PARSE_ERROR, e.getMessage());
        }
        return processRows(rows, errors, batchNo, original, operator);
    }

    private ImportResultDTO processRows(List<ImportRow> rows, List<ImportErrorRow> errors,
                                        String batchNo, String fileName, String operator) {
        ImportResultDTO result = new ImportResultDTO();
        result.setBatchNo(batchNo);
        result.setTotalRows(rows.size());

        int success = 0, fail = 0, skip = 0, anomaly = 0;
        int rowNo = 1;
        for (ImportRow r : rows) {
            rowNo++;
            try {
                String err = validate(r);
                if (err != null) {
                    fail++;
                    errors.add(new ImportErrorRow(rowNo, r.getSkuCode(), err));
                    continue;
                }
                if (r.getSerialNo() != null && !r.getSerialNo().isBlank()
                        && opLogMapper.selectCount(Wrappers.<ProductOpLog>lambdaQuery()
                                .eq(ProductOpLog::getSerialNo, r.getSerialNo().trim())) > 0) {
                    skip++;
                    errors.add(new ImportErrorRow(rowNo, r.getSkuCode(), "流水号已存在，幂等跳过"));
                    continue;
                }

                ProductOpLog log = new ProductOpLog();
                log.setSerialNo(trim(r.getSerialNo()));
                log.setSkuCode(trim(r.getSkuCode()));
                log.setName(trim(r.getName()));
                log.setCategory(trim(r.getCategory()));
                log.setOpType(trim(r.getOpType()).toUpperCase());
                log.setOpResult(trim(r.getOpResult()).toUpperCase());
                log.setFailReason(trim(r.getFailReason()));
                log.setOperator(trim(r.getOperator()) == null || r.getOperator().isBlank() ? operator : trim(r.getOperator()));
                log.setOpTime(parseTime(r.getOpTime()));
                log.setBatchNo(batchNo);
                opLogMapper.insert(log);

                if ("SUCCESS".equals(log.getOpResult())) {
                    applySuccessToProduct(log);
                    success++;
                } else {
                    createAnomaly(log);
                    anomaly++;
                    success++;
                }
            } catch (Exception e) {
                fail++;
                errors.add(new ImportErrorRow(rowNo, r.getSkuCode(), "入库异常: " + e.getMessage()));
            }
        }

        if (!errors.isEmpty()) {
            result.setErrorFileName(writeErrorExcel(batchNo, errors));
        }
        result.setSuccessRows(success);
        result.setFailRows(fail);
        result.setSkipRows(skip);
        result.setAnomalyCount(anomaly);
        result.setErrors(errors.size() > 100 ? errors.subList(0, 100) : errors);

        ImportBatch batch = new ImportBatch();
        batch.setBatchNo(batchNo);
        batch.setFileName(fileName);
        batch.setTotalRows(rows.size());
        batch.setSuccessRows(success);
        batch.setFailRows(fail);
        batch.setSkipRows(skip);
        batch.setStatus("DONE");
        batch.setOperator(operator);
        batch.setErrorFile(result.getErrorFileName());
        batchMapper.insert(batch);
        log.info("[zr] 导入完成 batch={} total={} success={} fail={} anomaly={}", batchNo, rows.size(), success, fail, anomaly);
        return result;
    }

    private void applySuccessToProduct(ProductOpLog log) {
        Product exist = productMapper.selectOne(Wrappers.<Product>lambdaQuery().eq(Product::getSkuCode, log.getSkuCode()));
        if ("DELETE".equals(log.getOpType())) {
            if (exist != null) productMapper.deleteById(exist.getId());
            return;
        }
        Product p = exist == null ? new Product() : exist;
        p.setSkuCode(log.getSkuCode());
        p.setName(log.getName());
        p.setCategory(log.getCategory());
        p.setBatchNo(log.getBatchNo());
        if (exist == null) {
            p.setStatus(1);
            p.setStock(0);
            productMapper.insert(p);
        } else {
            productMapper.updateById(p);
        }
    }

    private void createAnomaly(ProductOpLog log) {
        AnomalyRecord a = new AnomalyRecord();
        a.setAnomalyNo("ANOM-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
        a.setOpLogId(log.getId());
        a.setSkuCode(log.getSkuCode());
        a.setName(log.getName());
        a.setCategory(log.getCategory());
        a.setAnomalyType(log.getOpType() + "_FAILED");
        a.setSeverity(computeSeverity(log));
        a.setStatus("PENDING");
        a.setFailReason(log.getFailReason());
        anomalyMapper.insert(a);

        AnomalyStatusLog sl = new AnomalyStatusLog();
        sl.setAnomalyId(a.getId());
        sl.setAnomalyNo(a.getAnomalyNo());
        sl.setToStatus("PENDING");
        sl.setOperator("system");
        sl.setNote("导入自动识别并生成异常台账");
        statusLogMapper.insert(sl);
    }

    private String computeSeverity(ProductOpLog log) {
        String reason = log.getFailReason() == null ? "" : log.getFailReason();
        if (reason.contains("权限") || reason.contains("引用") || reason.contains("并发")) return "HIGH";
        long cnt = opLogMapper.selectCount(Wrappers.<ProductOpLog>lambdaQuery()
                .eq(ProductOpLog::getSkuCode, log.getSkuCode())
                .eq(ProductOpLog::getOpResult, "FAILED"));
        if (cnt >= 3) return "HIGH";
        if (cnt >= 2) return "MEDIUM";
        return "LOW";
    }

    private String validate(ImportRow r) {
        if (isBlank(r.getSkuCode())) return "商品编码不能为空";
        if (isBlank(r.getName())) return "商品名称不能为空";
        if (isBlank(r.getCategory())) return "分类不能为空";
        String t = trim(r.getOpType()).toUpperCase();
        if (!VALID_TYPES.contains(t)) return "操作类型非法: " + r.getOpType();
        String res = trim(r.getOpResult()).toUpperCase();
        if (!VALID_RESULTS.contains(res)) return "操作结果非法: " + r.getOpResult();
        if ("FAILED".equals(res) && isBlank(r.getFailReason())) return "失败记录必须填写失败原因";
        if (!isBlank(r.getPurchasePrice())) parseDecimal(r.getPurchasePrice(), "采购价");
        if (!isBlank(r.getSalePrice())) parseDecimal(r.getSalePrice(), "销售价");
        if (!isBlank(r.getStock())) parseDecimal(r.getStock(), "库存");
        return null;
    }

    private BigDecimal parseDecimal(String s, String label) {
        try { return new BigDecimal(s.trim()); }
        catch (Exception e) { throw new IllegalArgumentException(label + "不是合法数字: " + s); }
    }

    private LocalDateTime parseTime(String s) {
        if (isBlank(s)) return LocalDateTime.now();
        try { return LocalDateTime.parse(s.trim().replace('/', '-'), DTF); }
        catch (Exception e) { return LocalDateTime.now(); }
    }

    private String writeErrorExcel(String batchNo, List<ImportErrorRow> errors) {
        try {
            Path dir = Path.of(props.getStorage().getExportDir());
            Files.createDirectories(dir);
            String name = "错误明细_" + batchNo + ".xlsx";
            File f = dir.resolve(name).toFile();
            EasyExcel.write(f, ImportErrorRow.class).sheet("错误明细-zr").doWrite(errors);
            return name;
        } catch (Exception e) {
            log.warn("[zr] 错误明细导出失败: {}", e.getMessage());
            return null;
        }
    }

    private List<ImportRow> readCsv(InputStream in) throws Exception {
        byte[] bytes = in.readAllBytes();
        String text = new String(bytes, detectCharset(bytes));
        List<ImportRow> out = new ArrayList<>();
        String[] lines = text.split("\\r?\\n");
        for (int i = 1; i < lines.length; i++) {
            String line = lines[i].trim();
            if (line.isEmpty()) continue;
            String[] c = splitCsv(line);
            ImportRow r = new ImportRow();
            if (c.length > 0) r.setBatchNo(c[0]);
            if (c.length > 1) r.setSerialNo(c[1]);
            if (c.length > 2) r.setSkuCode(c[2]);
            if (c.length > 3) r.setName(c[3]);
            if (c.length > 4) r.setCategory(c[4]);
            if (c.length > 5) r.setBrand(c[5]);
            if (c.length > 6) r.setSpec(c[6]);
            if (c.length > 7) r.setUnit(c[7]);
            if (c.length > 8) r.setPurchasePrice(c[8]);
            if (c.length > 9) r.setSalePrice(c[9]);
            if (c.length > 10) r.setStock(c[10]);
            if (c.length > 11) r.setOpType(c[11]);
            if (c.length > 12) r.setOpResult(c[12]);
            if (c.length > 13) r.setFailReason(c[13]);
            if (c.length > 14) r.setOperator(c[14]);
            if (c.length > 15) r.setOpTime(c[15]);
            out.add(r);
        }
        return out;
    }

    private Charset detectCharset(byte[] bytes) {
        String gbk = new String(bytes, Charset.forName("GBK"));
        return gbk.contains("商品编码") ? Charset.forName("GBK") : Charset.forName("UTF-8");
    }

    private String[] splitCsv(String line) {
        List<String> parts = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < line.length(); i++) {
            char ch = line.charAt(i);
            if (ch == '"') {
                if (quoted && i + 1 < line.length() && line.charAt(i + 1) == '"') { cur.append('"'); i++; }
                else quoted = !quoted;
            } else if (ch == ',' && !quoted) {
                parts.add(cur.toString().trim()); cur.setLength(0);
            } else cur.append(ch);
        }
        parts.add(cur.toString().trim());
        return parts.toArray(new String[0]);
    }

    private boolean isBlank(String s) { return s == null || s.trim().isEmpty(); }
    private String trim(String s) { return s == null ? null : s.trim(); }
}
