package com.quickbite.modules.cart.internal;

import com.quickbite.platform.api.ApiException;
import org.springframework.http.HttpStatus;

/**
 * 购物车接口可预期的业务异常，携带对外 HTTP 状态与稳定业务错误码。
 */
public final class CartException extends ApiException {

    private static final long serialVersionUID = 1L;

    private CartException(HttpStatus status, int code, String message) {
        super(status, code, message);
    }

    /**
     * @param message 可读错误信息
     * @return 400 参数错误
     */
    public static CartException badRequest(String message) {
        return new CartException(HttpStatus.BAD_REQUEST, 40000, message);
    }

    /**
     * @param message 可读错误信息
     * @return 404 菜品、门店或购物车行不存在错误
     */
    public static CartException notFound(String message) {
        return new CartException(HttpStatus.NOT_FOUND, 40400, message);
    }

    /**
     * @param message 可读错误信息
     * @return 409 菜品不可售或数量超限等状态冲突错误
     */
    public static CartException conflict(String message) {
        return new CartException(HttpStatus.CONFLICT, 40900, message);
    }
}
