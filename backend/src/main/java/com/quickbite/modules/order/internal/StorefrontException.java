package com.quickbite.modules.order.internal;

import com.quickbite.platform.api.ApiException;
import org.springframework.http.HttpStatus;

/**
 * 点餐门面只读查询可预期的业务异常，携带对外 HTTP 状态与稳定业务错误码。
 */
public final class StorefrontException extends ApiException {

    private static final long serialVersionUID = 1L;

    private StorefrontException(HttpStatus status, int code, String message) {
        super(status, code, message);
    }

    /**
     * @param message 可读错误信息
     * @return 400 参数错误
     */
    public static StorefrontException badRequest(String message) {
        return new StorefrontException(HttpStatus.BAD_REQUEST, 40000, message);
    }

    /**
     * @param message 可读错误信息
     * @return 404 门店不存在错误
     */
    public static StorefrontException notFound(String message) {
        return new StorefrontException(HttpStatus.NOT_FOUND, 40400, message);
    }
}
