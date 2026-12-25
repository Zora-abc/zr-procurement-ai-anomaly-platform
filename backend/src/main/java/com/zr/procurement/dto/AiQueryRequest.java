package com.zr.procurement.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class AiQueryRequest {
    @NotBlank(message = "问题不能为空")
    private String question;
}
