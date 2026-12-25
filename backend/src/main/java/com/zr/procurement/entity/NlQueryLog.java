package com.zr.procurement.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.LocalDateTime;

@Data
@TableName("nl_query_log")
public class NlQueryLog {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String question;
    private String generatedSql;
    private String chartType;
    private String riskLevel;
    private Integer confirmed;
    private Integer blocked;
    private String blockReason;
    private Integer resultRows;
    private Integer costMs;
    private Long userId;
    private LocalDateTime createTime;
}
