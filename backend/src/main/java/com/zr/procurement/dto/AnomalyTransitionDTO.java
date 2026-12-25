package com.zr.procurement.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class AnomalyTransitionDTO {
    @NotBlank(message = "目标状态不能为空")
    private String toStatus;
    @NotBlank(message = "处理备注不能为空")
    private String note;
    private String handler;
}
