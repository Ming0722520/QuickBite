package com.quickbite.modules.cart.internal;

/**
 * 修改购物车行数量请求体。
 *
 * @param quantity 目标数量，必填，取值 1 至 99
 */
public record CartItemUpdateRequest(Integer quantity) {}
