package com.zr.procurement.common;

import lombok.Data;
import java.io.Serializable;

/**
 * zr 统一响应体
 */
@Data
public class ZrResult<T> implements Serializable {
    private int code;
    private String message;
    private T data;
    private long timestamp = System.currentTimeMillis();

    public static <T> ZrResult<T> ok(T data) {
        ZrResult<T> r = new ZrResult<>();
        r.code = 200;
        r.message = "success";
        r.data = data;
        return r;
    }

    public static <T> ZrResult<T> ok() {
        return ok(null);
    }

    public static <T> ZrResult<T> fail(int code, String message) {
        ZrResult<T> r = new ZrResult<>();
        r.code = code;
        r.message = message;
        return r;
    }

    public static <T> ZrResult<T> fail(ErrorCode errorCode) {
        return fail(errorCode.getCode(), errorCode.getMessage());
    }
}
