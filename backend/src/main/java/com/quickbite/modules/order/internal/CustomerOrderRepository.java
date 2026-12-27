package com.quickbite.modules.order.internal;

import com.quickbite.modules.order.OrderStatus;
import com.quickbite.platform.persistence.JdbcTime;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * 当前顾客订单摘要的只读查询仓储。
 */
@Repository
public class CustomerOrderRepository {

    private final JdbcClient jdbcClient;

    /**
     * @param jdbcClient 显式 SQL 客户端
     */
    public CustomerOrderRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /**
     * 查询指定顾客的全部订单摘要，按下单时间倒序排列。
     *
     * @param userId 当前顾客用户 ID
     * @return 顾客订单摘要列表
     */
    public List<CustomerOrderSummaryView> listByUser(long userId) {
        return jdbcClient
                .sql(
                        """
                        SELECT o.order_id,
                               o.store_id,
                               s.name AS store_name,
                               o.status,
                               o.total_amount,
                               COALESCE(
                                   (
                                       SELECT SUM(oi.quantity)
                                         FROM order_item oi
                                        WHERE oi.order_id = o.order_id
                                   ),
                                   0
                               ) AS item_count,
                               o.delivery_address,
                               o.paid_at,
                               o.created_at,
                               o.updated_at
                          FROM orders o
                          JOIN store s ON s.store_id = o.store_id
                         WHERE o.user_id = :userId
                         ORDER BY o.created_at DESC, o.order_id DESC
                        """)
                .param("userId", userId)
                .query((resultSet, rowNumber) -> new CustomerOrderSummaryView(
                        resultSet.getLong("order_id"),
                        resultSet.getLong("store_id"),
                        resultSet.getString("store_name"),
                        OrderStatus.valueOf(resultSet.getString("status")),
                        resultSet.getBigDecimal("total_amount"),
                        resultSet.getLong("item_count"),
                        resultSet.getString("delivery_address"),
                        JdbcTime.instant(resultSet, "paid_at"),
                        JdbcTime.instant(resultSet, "created_at"),
                        JdbcTime.instant(resultSet, "updated_at")))
                .list();
    }
}
