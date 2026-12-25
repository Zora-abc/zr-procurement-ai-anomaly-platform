package com.zr.procurement.vo;

import lombok.Data;
import java.util.List;
import java.util.Map;

/**
 * AI 问数预览结果 - zr
 */
@Data
public class AiQueryPreviewVO {
    private String previewToken;
    private String question;
    private String sql;
    private String chartType;
    @com.fasterxml.jackson.annotation.JsonProperty("xAxis")
    private String xAxis;
    @com.fasterxml.jackson.annotation.JsonProperty("yAxis")
    private String yAxis;
    private String explanation;
    /** 当前问数引擎标签（如 DeepSeek / 通义千问 / 本地规则引擎） */
    private String provider;
    private String riskLevel;
    private boolean allowed;
    private String blockReason;
    private List<String> columns;
    private List<Map<String, Object>> previewRows;
    private int previewCount;
    private long costMs;
}
