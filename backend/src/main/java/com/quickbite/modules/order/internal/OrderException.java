package com.quickbite.modules.order.internal;

import com.quickbite.platform.api.ApiException;
import org.springframework.http.HttpStatus;

/**
 * 订单锁单、收银台付款与取消接口可预期的业务异常，携带对外 HTTP 状态与稳定业务错误码。
 */
public final class OrderException extends ApiException {

    private static final long serialVersionUID = 1L;

    private OrderException(HttpStatus status, int code, String message) {
        super(status, code, message);
    }

    /**
     * @param message 可读错误信息
     * @return 400 参数错误
     */
    public static OrderException badRequest(String message) {
        return new OrderException(HttpStatus.BAD_REQUEST, 40000, message);
    }

    /**
     * @param message 可读错误信息
     * @return 403 非订单所有者错误
     */
    public static OrderException forbidden(String message) {
        return new OrderException(HttpStatus.FORBIDDEN, 40300, message);
    }

    /**
     * @param message 可读错误信息
     * @return 404 订单、门店或收货地址不存在错误
     */
    public static OrderException notFound(String message) {
        return new OrderException(HttpStatus.NOT_FOUND, 40400, message);
    }

    /**
     * @param message 可读错误信息
     * @return 409 购物车状态、门店营业状态或订单状态冲突错误
     */
    public static OrderException conflict(String message) {
        return new OrderException(HttpStatus.CONFLICT, 40900, message);
    }
}
