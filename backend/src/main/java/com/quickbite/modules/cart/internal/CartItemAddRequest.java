package com.quickbite.modules.cart.internal;

/**
 * 加购请求体。
 *
 * @param itemId 菜品 ID，必填且必须存在并可售
 * @param quantity 本次加购数量，必填，取值 1 至 99；与已有数量累加后不得超过 99
 */
public record CartItemAddRequest(Long itemId, Integer quantity) {}
