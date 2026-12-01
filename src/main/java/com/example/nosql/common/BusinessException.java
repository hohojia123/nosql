package com.example.nosql.common;

/**
 * 业务异常：由 Service 抛出，GlobalExceptionHandler 统一转成 Result。
 * code 约定：400 参数非法、401 未登录、404 不存在、409 冲突/库存不足、500 兜底。
 */
public class BusinessException extends RuntimeException {

    private final int code;

    public BusinessException(String message) {
        this(500, message);
    }

    public BusinessException(int code, String message) {
        super(message);
        this.code = code;
    }

    public int getCode() {
        return code;
    }
}
