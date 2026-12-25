package com.zr.procurement.dto;

import com.alibaba.excel.annotation.ExcelProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ImportErrorRow {
    @ExcelProperty("行号")
    private Integer rowNo;
    @ExcelProperty("商品编码")
    private String skuCode;
    @ExcelProperty("错误原因")
    private String errorReason;
}
