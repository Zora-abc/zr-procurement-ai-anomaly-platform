package com.zr.procurement.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.LocalDateTime;

@Data
@TableName("anomaly_status_log")
public class AnomalyStatusLog {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long anomalyId;
    private String anomalyNo;
    private String fromStatus;
    private String toStatus;
    private String operator;
    private String note;
    private LocalDateTime createTime;
}
