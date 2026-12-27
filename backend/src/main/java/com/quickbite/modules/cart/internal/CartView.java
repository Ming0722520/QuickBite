package com.quickbite.modules.cart.internal;

import java.math.BigDecimal;
import java.util.List;

/**
 * 指定门店的单店购物车快照。
 *
 * @param storeId 门店 ID
 * @param storeName 门店名称
 * @param storeOpen 门店当前是否营业，对应 {@code store.is_open}
 * @param items 该门店关联的购物车明细行，按加入顺序排列
 * @param totalQuantity 购物车总件数，等于各行数量之和
 * @param subtotal 商品小计，等于各行小计之和
 * @param hasUnavailableItems 是否存在已下架菜品；存在时前端应阻止进入结算
 */
public record CartView(
        long storeId,
        String storeName,
        boolean storeOpen,
        List<CartItemView> items,
        int totalQuantity,
        BigDecimal subtotal,
        boolean hasUnavailableItems) {}
