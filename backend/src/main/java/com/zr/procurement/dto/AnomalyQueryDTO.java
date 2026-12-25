package com.zr.procurement.dto;

import lombok.Data;

@Data
public class AnomalyQueryDTO {
    private Integer current = 1;
    private Integer size = 10;
    private String anomalyType;
    private String severity;
    private String status;
    private String category;
    private String keyword;
    private String startDate;
    private String endDate;
}
