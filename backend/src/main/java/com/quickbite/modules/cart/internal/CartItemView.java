package com.quickbite.modules.cart.internal;

import java.math.BigDecimal;

/**
 * 门店购物车明细行视图片段，包含菜品当前价格与是否可售。
 *
 * @param cartItemId 购物车行 ID
 * @param itemId 菜品 ID
 * @param itemName 菜品名称
 * @param description 菜品描述；未填写时为 {@code null}
 * @param imageUrl 菜品图片地址；未上传时为 {@code null}
 * @param unitPrice 菜品当前单价
 * @param quantity 加购数量，取值 1 至 99
 * @param lineTotal 行小计，等于单价乘以数量并保留两位小数
 * @param available 菜品当前是否可售
 */
public record CartItemView(
        long cartItemId,
        long itemId,
        String itemName,
        String description,
        String imageUrl,
        BigDecimal unitPrice,
        int quantity,
        BigDecimal lineTotal,
        boolean available) {}
