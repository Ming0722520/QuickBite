package com.quickbite.modules.order.internal;

/**
 * 收银台付款请求体。
 *
 * @param paymentMethod 付款方式，必填，仅支持 {@code CARD}、{@code WALLET}、{@code CASH}，大小写不敏感
 */
public record PayOrderRequest(String paymentMethod) {}
