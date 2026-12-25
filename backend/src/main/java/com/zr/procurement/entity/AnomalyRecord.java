package com.zr.procurement.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;
import java.time.LocalDateTime;

@Data
@TableName("anomaly_record")
public class AnomalyRecord {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String anomalyNo;
    private Long opLogId;
    private String skuCode;
    private String name;
    private String category;
    private String anomalyType;
    private String severity;
    private String status;
    private String failReason;
    private String handler;
    private String handleNote;
    private LocalDateTime handleTime;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
    @Version
    private Integer version;
}
