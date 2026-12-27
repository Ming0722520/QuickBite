package com.quickbite.modules.order.internal;

import com.quickbite.modules.order.OrderStatus;
import java.math.BigDecimal;
import java.time.Instant;

/**
 * 当前顾客订单列表中的订单摘要。
 *
 * @param orderId 订单 ID
 * @param storeId 门店 ID
 * @param storeName 下单门店名称
 * @param status 订单当前状态
 * @param totalAmount 订单总额
 * @param itemCount 订单菜品总件数，按明细数量求和
 * @param deliveryAddress 下单时的收货地址快照
 * @param paidAt 付款时间；未付款时为 {@code null}
 * @param createdAt 下单时间
 * @param updatedAt 最近更新时间
 */
public record CustomerOrderSummaryView(
        long orderId,
        long storeId,
        String storeName,
        OrderStatus status,
        BigDecimal totalAmount,
        long itemCount,
        String deliveryAddress,
        Instant paidAt,
        Instant createdAt,
        Instant updatedAt) {}
