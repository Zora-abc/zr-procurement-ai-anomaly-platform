package com.zr.procurement.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.LocalDateTime;

@Data
@TableName("product_op_log")
public class ProductOpLog {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String serialNo;
    private String skuCode;
    private String name;
    private String category;
    private String opType;
    private String opResult;
    private String failReason;
    private String operator;
    private LocalDateTime opTime;
    private String batchNo;
    private LocalDateTime createTime;
}
