package com.quickbite.modules.cart;

import java.math.BigDecimal;

/**
 * 门店维度购物车行快照，携带结算所需的菜品名称与当前单价。
 *
 * <p>由购物车模块从 {@code cart_item} 与 {@code menu_item} 只读关联得到，
 * 供订单结算事务读取并写入 {@code order_item} 价格快照。
 *
 * @param cartItemId 购物车行 ID，对应 {@code cart_item.cart_item_id}
 * @param itemId 菜品 ID，对应 {@code menu_item.item_id}
 * @param itemName 菜品当前名称
 * @param unitPrice 菜品当前单价，对应 {@code menu_item.price}
 * @param quantity 加购数量，取值 1 至 99
 * @param available 菜品当前是否可售，对应 {@code menu_item.is_available}
 */
public record CartLine(
        long cartItemId, long itemId, String itemName, BigDecimal unitPrice, int quantity, boolean available) {}
