package com.quickbite.modules.order.internal;

/**
 * 确认页锁单请求体。
 *
 * @param storeId 下单门店 ID，必填；只结算该门店的购物车行
 * @param addressId 收货地址 ID，必填且必须属于当前顾客
 * @param remark 订单备注，可选；去除首尾空白后最长 255 字符，空串按未填写处理
 */
public record CreateOrderRequest(Long storeId, Long addressId, String remark) {}
