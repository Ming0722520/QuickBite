package com.quickbite.modules.order;

import java.math.BigDecimal;

/**
 * 订单明细行快照，对应 {@code order_item} 表中的菜名与成交单价快照。
 *
 * @param itemId 原菜品 ID；菜品被物理删除后为 {@code null}
 * @param itemName 下单时快照的菜品名称
 * @param unitPrice 下单时快照的成交单价
 * @param quantity 下单数量，取值 1 至 99
 * @param lineTotal 行小计，由成交单价乘以数量计算得出，不落库
 */
public record OrderLine(Long itemId, String itemName, BigDecimal unitPrice, int quantity, BigDecimal lineTotal) {}
