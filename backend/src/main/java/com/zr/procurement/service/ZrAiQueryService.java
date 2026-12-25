package com.zr.procurement.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.zr.procurement.common.ErrorCode;
import com.zr.procurement.common.ZrBizException;
import com.zr.procurement.config.ZrProperties;
import com.zr.procurement.dto.AiConfirmRequest;
import com.zr.procurement.dto.AiQueryRequest;
import com.zr.procurement.entity.NlQueryLog;
import com.zr.procurement.entity.SchemaMeta;
import com.zr.procurement.mapper.NlQueryLogMapper;
import com.zr.procurement.mapper.SchemaMetaMapper;
import com.zr.procurement.vo.AiQueryPreviewVO;
import com.zr.procurement.vo.QueryResultVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * zr · 自然语言智能问数服务
 * 生成 SQL → 五重护栏 → 结果预览 → 人工确认 → 只读执行 → 留痕
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class ZrAiQueryService {

    private final ZrLlmClient llmClient;
    private final ZrSqlGuard sqlGuard;
    private final SchemaMetaMapper schemaMetaMapper;
    private final NlQueryLogMapper queryLogMapper;
    private final ZrProperties props;
    @Qualifier("readOnlyJdbcTemplate")
    private final JdbcTemplate readOnlyJdbcTemplate;
    private final ObjectMapper objectMapper = new ObjectMapper();

    /** 预览令牌缓存：确认前 SQL 不可被篡改 */
    private final Map<String, PreviewCache> cache = new ConcurrentHashMap<>();
    private static final long TTL_MS = 30 * 60 * 1000L;

    private record PreviewCache(String sql, String chartType, String xAxis, String yAxis, String question, long ts) {}

    public AiQueryPreviewVO preview(AiQueryRequest req, Long userId) {
        long start = System.currentTimeMillis();
        String question = req.getQuestion().trim();
        AiQueryPreviewVO vo = new AiQueryPreviewVO();
        vo.setQuestion(question);

        String raw;
        try {
            raw = llmClient.generate(buildSystemPrompt(), question);
            JsonNode node = objectMapper.readTree(raw);
            vo.setSql(node.path("sql").asText("").trim());
            String chart = node.path("chartType").asText("table").trim().toLowerCase(Locale.ROOT);
            vo.setChartType(Set.of("bar", "line", "pie", "table").contains(chart) ? chart : "table");
            vo.setXAxis(node.path("xAxis").asText(""));
            vo.setYAxis(node.path("yAxis").asText(""));
            String explain = node.path("explanation").asText("");
            vo.setExplanation(aiProviderLabel() + (explain.isBlank() ? "" : " · " + explain));
        } catch (Exception e) {
            saveLog(question, null, null, null, 0, 1, "AI 生成失败: " + e.getMessage(), 0, userId, start);
            throw new ZrBizException(ErrorCode.AI_CALL_ERROR, e.getMessage());
        }
        vo.setProvider(aiProviderLabel());

        String sql = vo.getSql();
        if (sql == null || sql.isBlank()) {
            vo.setAllowed(false);
            vo.setBlockReason("无法根据问题生成可靠的查询语句，请换个问法");
            saveLog(question, null, vo.getChartType(), null, 0, 1, vo.getBlockReason(), 0, userId, start);
            return vo;
        }

        // 第 1~4 重护栏
        ZrSqlGuard.GuardResult guard;
        try {
            guard = sqlGuard.validate(sql);
        } catch (ZrBizException e) {
            vo.setAllowed(false);
            vo.setBlockReason(e.getMessage());
            saveLog(question, sql, vo.getChartType(), "BLOCKED", 0, 1, e.getMessage(), 0, userId, start);
            return vo;
        }
        String safeSql = guard.safeSql();
        vo.setSql(safeSql);
        vo.setRiskLevel(guard.riskLevel());

        // 第 5 重：EXPLAIN 预检 + 预览查询（只读连接）
        try {
            readOnlyJdbcTemplate.queryForList("EXPLAIN " + safeSql);
            String previewSql = limitPreview(safeSql, props.getSqlGuard().getPreviewRows());
            List<Map<String, Object>> rows = normalizeRows(readOnlyJdbcTemplate.queryForList(previewSql));
            vo.setColumns(rows.isEmpty() ? List.of() : new ArrayList<>(rows.get(0).keySet()));
            vo.setPreviewRows(rows);
            vo.setPreviewCount(rows.size());
            vo.setAllowed(true);
        } catch (Exception e) {
            vo.setAllowed(false);
            vo.setBlockReason("EXPLAIN 预检或预览执行失败: " + e.getMessage());
            saveLog(question, safeSql, vo.getChartType(), guard.riskLevel(), 0, 1, vo.getBlockReason(), 0, userId, start);
            return vo;
        }

        String token = UUID.randomUUID().toString().replace("-", "");
        cache.put(token, new PreviewCache(safeSql, vo.getChartType(), vo.getXAxis(), vo.getYAxis(), question, System.currentTimeMillis()));
        evictExpired();
        vo.setPreviewToken(token);
        vo.setCostMs(System.currentTimeMillis() - start);
        saveLog(question, safeSql, vo.getChartType(), guard.riskLevel(), 0, 0, null, vo.getPreviewCount(), userId, start);
        return vo;
    }

    public QueryResultVO confirm(AiConfirmRequest req, Long userId) {
        long start = System.currentTimeMillis();
        PreviewCache pc = cache.get(req.getPreviewToken());
        if (pc == null || System.currentTimeMillis() - pc.ts() > TTL_MS) {
            throw new ZrBizException(ErrorCode.CONFIRM_REQUIRED, "预览已过期，请重新提问生成 SQL");
        }
        // 确认时再次校验，防止缓存被篡改
        ZrSqlGuard.GuardResult guard = sqlGuard.validate(pc.sql());
        long t0 = System.currentTimeMillis();
        List<Map<String, Object>> rows;
        try {
            rows = normalizeRows(readOnlyJdbcTemplate.queryForList(guard.safeSql()));
        } catch (Exception e) {
            saveLog(pc.question(), guard.safeSql(), pc.chartType(), guard.riskLevel(), 0, 1, e.getMessage(), 0, userId, t0);
            throw new ZrBizException(ErrorCode.SQL_EXEC_ERROR, e.getMessage());
        }
        QueryResultVO vo = new QueryResultVO();
        vo.setSql(guard.safeSql());
        vo.setChartType(pc.chartType());
        vo.setXAxis(pc.xAxis());
        vo.setYAxis(pc.yAxis());
        vo.setColumns(rows.isEmpty() ? List.of() : new ArrayList<>(rows.get(0).keySet()));
        vo.setRows(rows);
        vo.setRowCount(rows.size());
        vo.setProvider(aiProviderLabel());
        vo.setCostMs(System.currentTimeMillis() - start);
        saveLog(pc.question(), guard.safeSql(), pc.chartType(), guard.riskLevel(), 1, 0, null, rows.size(), userId, t0);
        return vo;
    }

    /** 当前引擎展示标签，前端可直接显示，用于标识真实模型 / 降级状态 */
    private String aiProviderLabel() {
        return switch (props.getAi().getProvider() == null ? "mock" : props.getAi().getProvider().toLowerCase()) {
            case "deepseek" -> "DeepSeek";
            case "qwen" -> "通义千问";
            case "ollama" -> "本地 Ollama";
            default -> "智能问数引擎";
        };
    }

    private String limitPreview(String sql, int previewRows) {
        return sql.replaceAll("(?i)\\bLIMIT\\s+\\d+", "LIMIT " + previewRows);
    }

    private List<Map<String, Object>> normalizeRows(List<Map<String, Object>> raw) {
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> r : raw) {
            Map<String, Object> m = new LinkedHashMap<>();
            r.forEach((k, v) -> {
                if (v == null) m.put(k, null);
                else if (v instanceof java.sql.Timestamp ts) m.put(k, sdf.format(ts));
                else if (v instanceof java.util.Date d) m.put(k, sdf.format(d));
                else if (v instanceof java.math.BigDecimal bd) m.put(k, bd.doubleValue());
                else if (v instanceof Number n) m.put(k, n);
                else m.put(k, v.toString());
            });
            out.add(m);
        }
        return out;
    }

    private void saveLog(String q, String sql, String chart, String risk, int confirmed, int blocked,
                         String reason, int rows, Long userId, long start) {
        try {
            NlQueryLog log = new NlQueryLog();
            log.setQuestion(q);
            log.setGeneratedSql(sql);
            log.setChartType(chart);
            log.setRiskLevel(risk);
            log.setConfirmed(confirmed);
            log.setBlocked(blocked);
            log.setBlockReason(reason);
            log.setResultRows(rows);
            log.setCostMs((int) (System.currentTimeMillis() - start));
            log.setUserId(userId);
            queryLogMapper.insert(log);
        } catch (Exception e) {
            log.warn("[zr] 查询留痕失败: {}", e.getMessage());
        }
    }

    private void evictExpired() {
        long now = System.currentTimeMillis();
        cache.entrySet().removeIf(e -> now - e.getValue().ts() > TTL_MS);
    }

    private String buildSystemPrompt() {
        List<SchemaMeta> metas = schemaMetaMapper.selectList(
                Wrappers.<SchemaMeta>lambdaQuery().eq(SchemaMeta::getQueryable, 1).orderByAsc(SchemaMeta::getTableName));
        StringBuilder sb = new StringBuilder();
        sb.append("你是采购商品数据分析助手。仅根据自然语言生成【单条 MySQL SELECT 语句】，");
        sb.append("严禁 INSERT/UPDATE/DELETE/DROP/ALTER 等任何写操作或多语句，不要臆造字段。\n");
        sb.append("硬性规则：\n");
        sb.append("1) 只能使用下面列出的表名与字段名，枚举值必须严格照抄，不得翻译或臆造；\n");
        sb.append("2) 时间字段：product.create_time、product_op_log.op_time、anomaly_record.create_time；\n");
        sb.append("3) xAxis/yAxis 必须与 SELECT 结果中的列名（英文别名）一致；\n");
        sb.append("4) 需要趋势时按日期分组，chartType 选 line；分类/占比选 bar 或 pie；明细选 table；\n");
        sb.append("5) 不要输出 markdown、注释或分号结尾，只输出一个合法 JSON 对象。\n");
        sb.append("可用表与字段（表名.字段(类型) 中文注释 [枚举] 示例）：\n");
        String lastTable = "";
        for (SchemaMeta m : metas) {
            if (!m.getTableName().equals(lastTable)) {
                sb.append("\n表 ").append(m.getTableName()).append("：\n");
                lastTable = m.getTableName();
            }
            sb.append("  ").append(m.getColumnName()).append("(").append(m.getDataType()).append(") ")
              .append(m.getComment() == null ? "" : m.getComment());
            if (m.getEnumValues() != null) sb.append(" [").append(m.getEnumValues()).append("]");
            sb.append(" 示例:").append(m.getSampleValue() == null ? "" : m.getSampleValue()).append("\n");
        }
        sb.append("\n参考示例：\n");
        sb.append("Q: 统计各分类商品数量\nS: SELECT category, COUNT(*) AS cnt FROM product WHERE deleted=0 GROUP BY category ORDER BY cnt DESC\n");
        sb.append("Q: 找出操作失败次数较多的商品\nS: SELECT sku_code, name, COUNT(*) AS fail_cnt FROM product_op_log WHERE op_result='FAILED' GROUP BY sku_code, name ORDER BY fail_cnt DESC\n");
        sb.append("Q: 生成本月异常记录汇总\nS: SELECT anomaly_type, severity, COUNT(*) AS cnt FROM anomaly_record WHERE DATE_FORMAT(create_time,'%Y-%m')=DATE_FORMAT(NOW(),'%Y-%m') GROUP BY anomaly_type, severity\n");
        sb.append("\n严格只输出 JSON，不要 markdown：");
        sb.append("{\"sql\":\"...\",\"chartType\":\"bar|line|pie|table\",\"xAxis\":\"维度字段\",\"yAxis\":\"指标字段\",\"explanation\":\"简短说明\"}");
        return sb.toString();
    }
}
