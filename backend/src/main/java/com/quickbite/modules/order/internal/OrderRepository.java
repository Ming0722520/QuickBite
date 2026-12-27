package com.quickbite.modules.order.internal;

import com.quickbite.modules.cart.CartLine;
import com.quickbite.modules.order.OrderDetail;
import com.quickbite.modules.order.OrderLine;
import com.quickbite.modules.order.OrderStatus;
import com.quickbite.platform.persistence.JdbcTime;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

/**
 * 订单与订单明细 {@code orders}、{@code order_item} 的写入与只读快照查询仓储。
 *
 * <p>本仓储只写入归属表 {@code orders} 与 {@code order_item}；{@code store}、
 * {@code customer_address} 仅做锁单前的只读校验与快照读取，{@code cart_item} 的清空
 * 统一委托给 {@code CartSettlementPort}。
 */
@Repository
public class OrderRepository {

    private final JdbcClient jdbcClient;

    /**
     * @param jdbcClient 显式 SQL 客户端
     */
    public OrderRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /**
     * 查询订单归属与所属门店，用于写前鉴权。
     *
     * @param orderId 订单 ID
     * @return 订单存在时返回所有者、门店与当前状态
     */
    public Optional<OrderOwnership> findOwnership(long orderId) {
        return jdbcClient
                .sql(
                        """
                        SELECT user_id, store_id, status
                          FROM orders
                         WHERE order_id = :orderId
                        """)
                .param("orderId", orderId)
                .query((resultSet, rowNumber) -> new OrderOwnership(
                        resultSet.getLong("user_id"),
                        resultSet.getLong("store_id"),
                        OrderStatus.valueOf(resultSet.getString("status"))))
                .optional();
    }

    /**
     * 查询锁单所需门店营业信息。
     *
     * @param storeId 门店 ID
     * @return 门店存在时返回营业信息
     */
    Optional<StoreCheckoutInfo> findStore(long storeId) {
        return jdbcClient
                .sql(
                        """
                        SELECT store_id, name, city, address, phone, opening_hours, is_open
                          FROM store
                         WHERE store_id = :storeId
                        """)
                .param("storeId", storeId)
                .query((resultSet, rowNumber) -> new StoreCheckoutInfo(
                        resultSet.getLong("store_id"),
                        resultSet.getString("name"),
                        resultSet.getString("city"),
                        resultSet.getString("address"),
                        resultSet.getString("phone"),
                        resultSet.getString("opening_hours"),
                        resultSet.getBoolean("is_open")))
                .optional();
    }

    /**
     * 查询当前顾客指定收货地址，用于锁单时写入收货快照。
     *
     * @param userId 顾客用户 ID
     * @param addressId 收货地址 ID
     * @return 地址存在且属于当前顾客时返回地址快照
     */
    Optional<AddressSnapshot> findAddress(long userId, long addressId) {
        return jdbcClient
                .sql(
                        """
                        SELECT address_id, label, recipient_name, recipient_phone, city, address_line, is_default
                          FROM customer_address
                         WHERE address_id = :addressId
                           AND user_id = :userId
                        """)
                .param("addressId", addressId)
                .param("userId", userId)
                .query((resultSet, rowNumber) -> mapAddress(resultSet))
                .optional();
    }

    /**
     * 查询当前顾客的收货地址簿，默认地址优先、最近更新优先。
     *
     * @param userId 顾客用户 ID
     * @return 收货地址列表
     */
    List<AddressSnapshot> listAddresses(long userId) {
        return jdbcClient
                .sql(
                        """
                        SELECT address_id, label, recipient_name, recipient_phone, city, address_line, is_default
                          FROM customer_address
                         WHERE user_id = :userId
                         ORDER BY is_default DESC, updated_at DESC, address_id
                        """)
                .param("userId", userId)
                .query((resultSet, rowNumber) -> mapAddress(resultSet))
                .list();
    }

    /**
     * 插入待支付订单主记录并返回数据库生成的主键。
     *
     * @param userId 顾客用户 ID
     * @param storeId 门店 ID
     * @param addressId 收货地址 ID，写入后仍受外键 {@code ON DELETE SET NULL} 保护
     * @param contactName 收货人姓名快照
     * @param contactPhone 收货人电话快照
     * @param deliveryAddress 完整收货地址快照
     * @param remark 顾客备注；可为 {@code null}
     * @param totalAmount 订单总额
     * @return 新生成的 {@code orders.order_id}
     */
    long insertOrder(
            long userId,
            long storeId,
            long addressId,
            String contactName,
            String contactPhone,
            String deliveryAddress,
            String remark,
            BigDecimal totalAmount) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        int inserted = jdbcClient
                .sql(
                        """
                        INSERT INTO orders (
                            user_id, store_id, address_id, status, contact_name, contact_phone,
                            delivery_address, remark, total_amount, payment_method, paid_at,
                            created_at, updated_at
                        )
                        VALUES (
                            :userId, :storeId, :addressId, 'PENDING_PAYMENT', :contactName, :contactPhone,
                            :deliveryAddress, :remark, :totalAmount, NULL, NULL,
                            NOW(), NOW()
                        )
                        """)
                .param("userId", userId)
                .param("storeId", storeId)
                .param("addressId", addressId)
                .param("contactName", contactName)
                .param("contactPhone", contactPhone)
                .param("deliveryAddress", deliveryAddress)
                .param("remark", remark)
                .param("totalAmount", totalAmount)
                .update(keyHolder, "order_id");
        if (inserted != 1) {
            throw new IllegalStateException("Order row was not inserted.");
        }
        Number generatedId = Objects.requireNonNull(keyHolder.getKey(), "orders order_id was not generated.");
        return generatedId.longValue();
    }

    /**
     * 按购物车行顺序批量写入订单明细快照，快照菜名与当前成交单价。
     *
     * @param orderId 订单 ID
     * @param lines 已校验的门店购物车行
     */
    void insertOrderItems(long orderId, List<CartLine> lines) {
        for (CartLine line : lines) {
            int inserted = jdbcClient
                    .sql(
                            """
                            INSERT INTO order_item (order_id, item_id, item_name, unit_price, quantity)
                            VALUES (:orderId, :itemId, :itemName, :unitPrice, :quantity)
                            """)
                    .param("orderId", orderId)
                    .param("itemId", line.itemId())
                    .param("itemName", line.itemName())
                    .param("unitPrice", line.unitPrice())
                    .param("quantity", line.quantity())
                    .update();
            if (inserted != 1) {
                throw new IllegalStateException("Order item row was not inserted.");
            }
        }
    }

    /**
     * 条件推进订单 {@code PENDING_PAYMENT -> PAID}，同时写入付款方式与付款时间。
     *
     * @param orderId 订单 ID
     * @param userId 订单所有者用户 ID
     * @param paymentMethod 规范化后的付款方式
     * @return 仅当订单归属当前顾客且处于待支付状态并影响一行时返回 {@code true}
     */
    public boolean markPaid(long orderId, long userId, String paymentMethod) {
        return jdbcClient
                        .sql(
                                """
                        UPDATE orders
                           SET status = 'PAID',
                               payment_method = :paymentMethod,
                               paid_at = NOW(),
                               updated_at = NOW()
                         WHERE order_id = :orderId
                           AND user_id = :userId
                           AND status = 'PENDING_PAYMENT'
                        """)
                        .param("paymentMethod", paymentMethod)
                        .param("orderId", orderId)
                        .param("userId", userId)
                        .update()
                == 1;
    }

    /**
     * 条件推进订单 {@code PENDING_PAYMENT -> CANCELLED}。
     *
     * @param orderId 订单 ID
     * @param userId 订单所有者用户 ID
     * @return 仅当订单归属当前顾客且处于待支付状态并影响一行时返回 {@code true}
     */
    public boolean markCancelled(long orderId, long userId) {
        return jdbcClient
                        .sql(
                                """
                        UPDATE orders
                           SET status = 'CANCELLED',
                               updated_at = NOW()
                         WHERE order_id = :orderId
                           AND user_id = :userId
                           AND status = 'PENDING_PAYMENT'
                        """)
                        .param("orderId", orderId)
                        .param("userId", userId)
                        .update()
                == 1;
    }

    /**
     * 读取单张订单的完整基础快照。
     *
     * @param orderId 订单 ID
     * @return 订单存在时返回订单快照
     */
    public Optional<OrderDetail> findDetail(long orderId) {
        Optional<OrderHeaderRow> header = jdbcClient
                .sql(
                        """
                        SELECT o.order_id,
                               o.store_id,
                               s.name AS store_name,
                               o.status,
                               o.contact_name,
                               o.contact_phone,
                               o.delivery_address,
                               o.remark,
                               o.total_amount,
                               o.payment_method,
                               o.paid_at,
                               o.created_at,
                               o.updated_at
                          FROM orders o
                          JOIN store s ON s.store_id = o.store_id
                         WHERE o.order_id = :orderId
                        """)
                .param("orderId", orderId)
                .query((resultSet, rowNumber) -> mapHeaderRow(resultSet))
                .optional();
        if (header.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(assemble(header.get(), loadItems(orderId)));
    }

    /**
     * 查询当前顾客的订单历史，按锁单时间与订单 ID 倒序排列。
     *
     * @param userId 顾客用户 ID
     * @param status 可选状态筛选；为 {@code null} 时返回全部状态
     * @return 订单基础快照列表，每张订单的明细按 {@code order_item_id} 排序
     */
    public List<OrderDetail> listByUser(long userId, OrderStatus status) {
        String statusFilter = status == null ? "" : status.name();
        List<OrderHeaderRow> headers = jdbcClient
                .sql(
                        """
                        SELECT o.order_id,
                               o.store_id,
                               s.name AS store_name,
                               o.status,
                               o.contact_name,
                               o.contact_phone,
                               o.delivery_address,
                               o.remark,
                               o.total_amount,
                               o.payment_method,
                               o.paid_at,
                               o.created_at,
                               o.updated_at
                          FROM orders o
                          JOIN store s ON s.store_id = o.store_id
                         WHERE o.user_id = :userId
                           AND (:status = '' OR o.status = :status)
                         ORDER BY o.created_at DESC, o.order_id DESC
                        """)
                .param("userId", userId)
                .param("status", statusFilter)
                .query((resultSet, rowNumber) -> mapHeaderRow(resultSet))
                .list();
        if (headers.isEmpty()) {
            return List.of();
        }
        List<Long> orderIds = new ArrayList<>(headers.size());
        for (OrderHeaderRow header : headers) {
            orderIds.add(header.orderId());
        }
        Map<Long, List<OrderLine>> itemsByOrder = loadItems(orderIds);
        return headers.stream()
                .map(header -> assemble(header, itemsByOrder.getOrDefault(header.orderId(), List.of())))
                .toList();
    }

    private List<OrderLine> loadItems(long orderId) {
        return jdbcClient
                .sql(
                        """
                        SELECT order_id, item_id, item_name, unit_price, quantity
                          FROM order_item
                         WHERE order_id = :orderId
                         ORDER BY order_item_id
                        """)
                .param("orderId", orderId)
                .query((resultSet, rowNumber) -> mapItemRow(resultSet))
                .list()
                .stream()
                .map(OrderItemRow::line)
                .toList();
    }

    private Map<Long, List<OrderLine>> loadItems(List<Long> orderIds) {
        List<OrderItemRow> rows = jdbcClient
                .sql(
                        """
                        SELECT order_id, item_id, item_name, unit_price, quantity
                          FROM order_item
                         WHERE order_id IN (:orderIds)
                         ORDER BY order_id, order_item_id
                        """)
                .param("orderIds", orderIds)
                .query((resultSet, rowNumber) -> mapItemRow(resultSet))
                .list();
        Map<Long, List<OrderLine>> grouped = new LinkedHashMap<>();
        for (OrderItemRow row : rows) {
            grouped.computeIfAbsent(row.orderId(), ignored -> new ArrayList<>()).add(row.line());
        }
        return grouped;
    }

    private static OrderDetail assemble(OrderHeaderRow header, List<OrderLine> items) {
        return new OrderDetail(
                header.orderId(),
                header.storeId(),
                header.storeName(),
                header.status(),
                header.contactName(),
                header.contactPhone(),
                header.deliveryAddress(),
                header.remark(),
                header.totalAmount(),
                header.paymentMethod(),
                header.paidAt(),
                header.createdAt(),
                header.updatedAt(),
                items);
    }

    private static OrderHeaderRow mapHeaderRow(ResultSet resultSet) throws SQLException {
        return new OrderHeaderRow(
                resultSet.getLong("order_id"),
                resultSet.getLong("store_id"),
                resultSet.getString("store_name"),
                OrderStatus.valueOf(resultSet.getString("status")),
                resultSet.getString("contact_name"),
                resultSet.getString("contact_phone"),
                resultSet.getString("delivery_address"),
                resultSet.getString("remark"),
                resultSet.getBigDecimal("total_amount"),
                resultSet.getString("payment_method"),
                JdbcTime.instant(resultSet, "paid_at"),
                JdbcTime.instant(resultSet, "created_at"),
                JdbcTime.instant(resultSet, "updated_at"));
    }

    private static OrderItemRow mapItemRow(ResultSet resultSet) throws SQLException {
        BigDecimal unitPrice = resultSet.getBigDecimal("unit_price");
        int quantity = resultSet.getInt("quantity");
        BigDecimal lineTotal = unitPrice.multiply(BigDecimal.valueOf(quantity)).setScale(2, RoundingMode.HALF_UP);
        return new OrderItemRow(
                resultSet.getLong("order_id"),
                new OrderLine(
                        resultSet.getObject("item_id", Long.class),
                        resultSet.getString("item_name"),
                        unitPrice,
                        quantity,
                        lineTotal));
    }

    private static AddressSnapshot mapAddress(ResultSet resultSet) throws SQLException {
        return new AddressSnapshot(
                resultSet.getLong("address_id"),
                resultSet.getString("label"),
                resultSet.getString("recipient_name"),
                resultSet.getString("recipient_phone"),
                resultSet.getString("city"),
                resultSet.getString("address_line"),
                resultSet.getBoolean("is_default"));
    }

    /**
     * 订单归属与所属门店，用于写前鉴权与事件路由。
     *
     * @param userId 订单所有者用户 ID
     * @param storeId 订单所属门店 ID
     * @param status 订单当前状态
     */
    public record OrderOwnership(long userId, long storeId, OrderStatus status) {}

    /**
     * 锁单所需门店营业信息。
     *
     * @param storeId 门店 ID
     * @param name 门店名称
     * @param city 门店城市
     * @param address 门店街道地址
     * @param phone 门店电话
     * @param openingHours 营业时间文案
     * @param open 门店当前是否营业
     */
    record StoreCheckoutInfo(
            long storeId, String name, String city, String address, String phone, String openingHours, boolean open) {}

    /**
     * 收货地址快照读取结果。
     *
     * @param addressId 地址 ID
     * @param label 地址标签
     * @param recipientName 收货人姓名
     * @param recipientPhone 收货人电话
     * @param city 城市
     * @param addressLine 街道门牌
     * @param isDefault 是否默认地址
     */
    record AddressSnapshot(
            long addressId,
            String label,
            String recipientName,
            String recipientPhone,
            String city,
            String addressLine,
            boolean isDefault) {}

    private record OrderItemRow(long orderId, OrderLine line) {}

    private record OrderHeaderRow(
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
            Instant updatedAt) {}
}
