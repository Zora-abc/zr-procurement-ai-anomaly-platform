package com.zr.procurement.dto;

import com.alibaba.excel.annotation.ExcelProperty;
import lombok.Data;

/**
 * 导入模板行映射 - zr
 */
@Data
public class ImportRow {
    @ExcelProperty("批次号")
    private String batchNo;
    @ExcelProperty("操作流水号")
    private String serialNo;
    @ExcelProperty("商品编码")
    private String skuCode;
    @ExcelProperty("商品名称")
    private String name;
    @ExcelProperty("分类")
    private String category;
    @ExcelProperty("品牌")
    private String brand;
    @ExcelProperty("规格")
    private String spec;
    @ExcelProperty("单位")
    private String unit;
    @ExcelProperty("采购价")
    private String purchasePrice;
    @ExcelProperty("销售价")
    private String salePrice;
    @ExcelProperty("库存")
    private String stock;
    @ExcelProperty("操作类型")
    private String opType;
    @ExcelProperty("操作结果")
    private String opResult;
    @ExcelProperty("失败原因")
    private String failReason;
    @ExcelProperty("操作人")
    private String operator;
    @ExcelProperty("操作时间")
    private String opTime;
}
