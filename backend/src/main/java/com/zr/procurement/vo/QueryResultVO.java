package com.zr.procurement.vo;

import lombok.Data;
import java.util.List;
import java.util.Map;

@Data
public class QueryResultVO {
    private String sql;
    private String chartType;
    @com.fasterxml.jackson.annotation.JsonProperty("xAxis")
    private String xAxis;
    @com.fasterxml.jackson.annotation.JsonProperty("yAxis")
    private String yAxis;
    private String provider;
    private List<String> columns;
    private List<Map<String, Object>> rows;
    private int rowCount;
    private long costMs;
}
