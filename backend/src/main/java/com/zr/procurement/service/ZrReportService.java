package com.zr.procurement.service;

import com.alibaba.excel.EasyExcel;
import com.alibaba.excel.annotation.ExcelProperty;
import com.itextpdf.io.font.PdfEncodings;
import com.itextpdf.kernel.font.PdfFont;
import com.itextpdf.kernel.font.PdfFontFactory;
import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfWriter;
import com.itextpdf.layout.Document;
import com.itextpdf.layout.element.Cell;
import com.itextpdf.layout.element.Paragraph;
import com.itextpdf.layout.element.Table;
import com.zr.procurement.dto.AnomalyQueryDTO;
import com.zr.procurement.entity.AnomalyRecord;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.io.OutputStream;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * zr · 异常台账报表导出（Excel / PDF）
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class ZrReportService {

    private final ZrAnomalyService anomalyService;
    private static final DateTimeFormatter DTF = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    @Data
    public static class AnomalyExportRow {
        @ExcelProperty("异常编号")
        private String anomalyNo;
        @ExcelProperty("商品编码")
        private String skuCode;
        @ExcelProperty("商品名称")
        private String name;
        @ExcelProperty("分类")
        private String category;
        @ExcelProperty("异常类型")
        private String anomalyType;
        @ExcelProperty("等级")
        private String severity;
        @ExcelProperty("状态")
        private String status;
        @ExcelProperty("失败原因")
        private String failReason;
        @ExcelProperty("处理人")
        private String handler;
        @ExcelProperty("处理备注")
        private String handleNote;
        @ExcelProperty("产生时间")
        private String createTime;
    }

    public void exportExcel(AnomalyQueryDTO q, OutputStream out) {
        List<AnomalyRecord> records = anomalyService.listForExport(q);
        List<AnomalyExportRow> rows = records.stream().map(a -> {
            AnomalyExportRow r = new AnomalyExportRow();
            r.setAnomalyNo(a.getAnomalyNo());
            r.setSkuCode(a.getSkuCode());
            r.setName(a.getName());
            r.setCategory(a.getCategory());
            r.setAnomalyType(a.getAnomalyType());
            r.setSeverity(a.getSeverity());
            r.setStatus(a.getStatus());
            r.setFailReason(a.getFailReason());
            r.setHandler(a.getHandler());
            r.setHandleNote(a.getHandleNote());
            r.setCreateTime(a.getCreateTime() == null ? "" : a.getCreateTime().format(DTF));
            return r;
        }).toList();
        EasyExcel.write(out, AnomalyExportRow.class).sheet("异常台账-zr").doWrite(rows);
    }

    public void exportPdf(AnomalyQueryDTO q, OutputStream out) throws Exception {
        List<AnomalyRecord> records = anomalyService.listForExport(q);
        PdfFont font = loadChineseFont();
        PdfWriter writer = new PdfWriter(out);
        PdfDocument pdf = new PdfDocument(writer);
        Document doc = new Document(pdf);
        doc.add(new Paragraph("采购商品异常记录汇总报告")
                .setFont(font).setFontSize(18).setMarginBottom(6));
        doc.add(new Paragraph("生成时间: " + LocalDateTime.now().format(DTF) + "   |   共 " + records.size() + " 条异常")
                .setFont(font).setFontSize(9).setMarginBottom(12));

        long pending = records.stream().filter(r -> "PENDING".equals(r.getStatus())).count();
        long processing = records.stream().filter(r -> "PROCESSING".equals(r.getStatus())).count();
        long resolved = records.stream().filter(r -> "RESOLVED".equals(r.getStatus())).count();
        doc.add(new Paragraph("概览: 总数 " + records.size() + "  |  待处理 " + pending
                + "  |  处理中 " + processing + "  |  已解决 " + resolved)
                .setFont(font).setFontSize(10).setMarginBottom(12));

        String[] headers = {"异常编号", "商品名称", "异常类型", "等级", "状态", "失败原因"};
        Table table = new Table(headers.length);
        table.setWidth(com.itextpdf.layout.properties.UnitValue.createPercentValue(100));
        for (String h : headers) {
            table.addHeaderCell(new Cell().add(new Paragraph(h).setFont(font).setFontSize(8)));
        }
        for (AnomalyRecord a : records) {
            String[] vals = {
                    nvl(a.getAnomalyNo()), nvl(a.getName()), nvl(a.getAnomalyType()),
                    nvl(a.getSeverity()), nvl(a.getStatus()), nvl(a.getFailReason())
            };
            for (String v : vals) {
                table.addCell(new Cell().add(new Paragraph(v).setFont(font).setFontSize(7.5f)));
            }
        }
        doc.add(table);
        doc.close();
    }

    private PdfFont loadChineseFont() {
        String[] candidates = {
                "C:/Windows/Fonts/simhei.ttf",
                "C:/Windows/Fonts/simsun.ttc",
                "C:/Windows/Fonts/msyh.ttc"
        };
        for (String path : candidates) {
            try {
                return PdfFontFactory.createFont(path, PdfEncodings.IDENTITY_H);
            } catch (Exception ignored) {}
        }
        try {
            return PdfFontFactory.createFont();
        } catch (Exception e) {
            throw new IllegalStateException("无法加载中文字体", e);
        }
    }

    private String nvl(String s) { return s == null ? "" : s; }
}
