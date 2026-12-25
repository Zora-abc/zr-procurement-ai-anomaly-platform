package com.zr.procurement.common;

import lombok.Getter;

/**
 * 业务错误码 - zr
 */
@Getter
public enum ErrorCode {
    PARAM_ERROR(400, "参数错误"),
    UNAUTHORIZED(401, "未登录或登录已过期"),
    FORBIDDEN(403, "无权限访问"),
    NOT_FOUND(404, "资源不存在"),
    FILE_PARSE_ERROR(1001, "文件解析失败"),
    SQL_FORBIDDEN(2001, "AI 仅允许生成只读查询语句，已拦截危险操作"),
    SQL_INVALID(2002, "生成的 SQL 未通过安全校验"),
    SQL_EXEC_ERROR(2003, "SQL 执行失败"),
    AI_CALL_ERROR(2004, "AI 服务调用失败"),
    ANOMALY_STATUS_INVALID(3001, "异常的当前状态不允许该流转"),
    CONFIRM_REQUIRED(3002, "SQL 需要先预览并经人工确认"),
    SYSTEM_ERROR(500, "系统内部错误");

    private final int code;
    private final String message;

    ErrorCode(int code, String message) {
        this.code = code;
        this.message = message;
    }
}
