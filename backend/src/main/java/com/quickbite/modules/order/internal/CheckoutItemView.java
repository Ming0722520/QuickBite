package com.quickbite.modules.order.internal;

import java.math.BigDecimal;

/**
 * 结算确认页展示的购物车行快照。
 *
 * @param cartItemId 购物车行 ID
 * @param itemId 菜品 ID
 * @param itemName 菜品名称
 * @param unitPrice 菜品当前单价
 * @param quantity 加购数量
 * @param lineTotal 行小计
 * @param available 菜品当前是否可售
 */
public record CheckoutItemView(
        long cartItemId,
        long itemId,
        String itemName,
        BigDecimal unitPrice,
        int quantity,
        BigDecimal lineTotal,
        boolean available) {}
