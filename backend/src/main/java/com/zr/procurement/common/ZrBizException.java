package com.zr.procurement.common;

import lombok.Getter;

/**
 * 业务异常 - zr
 */
@Getter
public class ZrBizException extends RuntimeException {
    private final int code;

    public ZrBizException(ErrorCode errorCode) {
        super(errorCode.getMessage());
        this.code = errorCode.getCode();
    }

    public ZrBizException(ErrorCode errorCode, String detail) {
        super(errorCode.getMessage() + ": " + detail);
        this.code = errorCode.getCode();
    }

    public ZrBizException(int code, String message) {
        super(message);
        this.code = code;
    }
}
