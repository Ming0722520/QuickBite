package com.quickbite.modules.order;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * 订单基础信息快照，供顾客订单历史、收银台与订单详情接口返回。
 *
 * <p>收货人姓名、电话、完整地址与菜品名称、成交单价均为锁单时快照，
 * 后续地址簿或菜单变更不影响历史订单。
 *
 * @param orderId 订单 ID
 * @param storeId 门店 ID
 * @param storeName 门店名称
 * @param status 订单当前状态
 * @param contactName 下单时快照的收货人姓名
 * @param contactPhone 下单时快照的收货人电话
 * @param deliveryAddress 下单时快照的完整收货地址
 * @param remark 顾客备注；未填写时为 {@code null}
 * @param totalAmount 订单总额
 * @param paymentMethod 付款方式；未付款时为 {@code null}
 * @param paidAt 付款时间，UTC 时间点；未付款时为 {@code null}
 * @param createdAt 下单（锁单）时间，UTC 时间点
 * @param updatedAt 最近更新时间，UTC 时间点
 * @param items 订单明细快照
 */
public record OrderDetail(
        long orderId,
        long storeId,
        String storeName,
        OrderStatus status,
        String contactName,
        String contactPhone,
        String deliveryAddress,
        String remark,
        BigDecimal totalAmount,
        String paymentMethod,
        Instant paidAt,
        Instant createdAt,
        Instant updatedAt,
        List<OrderLine> items) {}
