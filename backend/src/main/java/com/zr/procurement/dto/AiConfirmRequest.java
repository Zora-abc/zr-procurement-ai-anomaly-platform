package com.zr.procurement.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class AiConfirmRequest {
    @NotBlank(message = "previewToken 不能为空")
    private String previewToken;
}
