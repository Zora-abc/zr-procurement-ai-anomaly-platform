package com.zr.procurement.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName("schema_meta")
public class SchemaMeta {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String tableName;
    private String columnName;
    private String dataType;
    private String comment;
    private String enumValues;
    private String sampleValue;
    private Integer queryable;
}
