package com.zr.procurement.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.LocalDateTime;

@Data
@TableName("import_batch")
public class ImportBatch {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String batchNo;
    private String fileName;
    private Integer totalRows;
    private Integer successRows;
    private Integer failRows;
    private Integer skipRows;
    private String status;
    private String operator;
    private String errorFile;
    private LocalDateTime createTime;
}
