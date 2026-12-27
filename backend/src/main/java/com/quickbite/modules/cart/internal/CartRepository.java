package com.quickbite.modules.cart.internal;

import com.quickbite.modules.cart.CartLine;
import com.quickbite.modules.cart.CartSettlementPort;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.OptionalLong;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * 购物车与门店菜品 {@code cart_item}、{@code menu_item}、{@code menu_category}、{@code store}
 * 的持久化仓储。
 *
 * <p>本仓储只写入归属表 {@code cart_item}；门店与菜品仅做只读关联查询，
 * 用于把无 {@code store_id} 冗余列的购物车行按所属门店隔离展示与结算。
 */
@Repository
public class CartRepository implements CartSettlementPort {

    private final JdbcClient jdbcClient;

    /**
     * @param jdbcClient 显式 SQL 客户端
     */
    public CartRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /**
     * 查询购物车展示所需的门店基础信息。
     *
     * @param storeId 门店 ID
     * @return 门店存在时返回门店引用
     */
    Optional<StoreRef> findStore(long storeId) {
        return jdbcClient
                .sql(
                        """
                        SELECT store_id, name, is_open
                          FROM store
                         WHERE store_id = :storeId
                        """)
                .param("storeId", storeId)
                .query((resultSet, rowNumber) -> new StoreRef(
                        resultSet.getLong("store_id"), resultSet.getString("name"), resultSet.getBoolean("is_open")))
                .optional();
    }

    /**
     * 查询菜品所属门店及当前可售状态。
     *
     * @param itemId 菜品 ID
     * @return 菜品存在时返回归属门店与可售标记
     */
    Optional<ItemTarget> findItem(long itemId) {
        return jdbcClient
                .sql(
                        """
                        SELECT mi.item_id, mc.store_id, mi.is_available
                          FROM menu_item mi
                          JOIN menu_category mc ON mc.category_id = mi.category_id
                         WHERE mi.item_id = :itemId
                        """)
                .param("itemId", itemId)
                .query((resultSet, rowNumber) -> new ItemTarget(
                        resultSet.getLong("item_id"),
                        resultSet.getLong("store_id"),
                        resultSet.getBoolean("is_available")))
                .optional();
    }

    /**
     * 对当前顾客的指定菜品购物车行加行锁并读取已有数量。
     *
     * @param userId 顾客用户 ID
     * @param itemId 菜品 ID
     * @return 已存在的购物车数量；未加购时为空
     */
    OptionalInt findQuantityForUpdate(long userId, long itemId) {
        Optional<Integer> quantity = jdbcClient
                .sql(
                        """
                        SELECT quantity
                          FROM cart_item
                         WHERE user_id = :userId
                           AND item_id = :itemId
                         FOR UPDATE
                        """)
                .param("userId", userId)
                .param("itemId", itemId)
                .query(Integer.class)
                .optional();
        return quantity.isEmpty() ? OptionalInt.empty() : OptionalInt.of(quantity.get());
    }

    /**
     * 新增一条购物车行。
     *
     * @param userId 顾客用户 ID
     * @param itemId 菜品 ID
     * @param quantity 加购数量
     * @return 实际插入行数
     */
    int insert(long userId, long itemId, int quantity) {
        return jdbcClient
                .sql(
                        """
                        INSERT INTO cart_item (user_id, item_id, quantity, created_at, updated_at)
                        VALUES (:userId, :itemId, :quantity, NOW(), NOW())
                        """)
                .param("userId", userId)
                .param("itemId", itemId)
                .param("quantity", quantity)
                .update();
    }

    /**
     * 按顾客与菜品更新已有购物车行的数量。
     *
     * @param userId 顾客用户 ID
     * @param itemId 菜品 ID
     * @param quantity 累加后的目标数量
     * @return 实际更新行数
     */
    int updateQuantity(long userId, long itemId, int quantity) {
        return jdbcClient
                .sql(
                        """
                        UPDATE cart_item
                           SET quantity = :quantity,
                               updated_at = NOW()
                         WHERE user_id = :userId
                           AND item_id = :itemId
                        """)
                .param("quantity", quantity)
                .param("userId", userId)
                .param("itemId", itemId)
                .update();
    }

    /**
     * 查询当前顾客拥有的购物车行所属门店。
     *
     * @param cartItemId 购物车行 ID
     * @param userId 顾客用户 ID
     * @return 购物车行存在且属于当前顾客时返回门店 ID
     */
    OptionalLong findStoreIdForOwnedItem(long cartItemId, long userId) {
        Optional<Long> storeId = jdbcClient
                .sql(
                        """
                        SELECT mc.store_id
                          FROM cart_item c
                          JOIN menu_item mi ON mi.item_id = c.item_id
                          JOIN menu_category mc ON mc.category_id = mi.category_id
                         WHERE c.cart_item_id = :cartItemId
                           AND c.user_id = :userId
                        """)
                .param("cartItemId", cartItemId)
                .param("userId", userId)
                .query(Long.class)
                .optional();
        return storeId.isEmpty() ? OptionalLong.empty() : OptionalLong.of(storeId.get());
    }

    /**
     * 按购物车行 ID 与顾客身份更新数量。
     *
     * @param cartItemId 购物车行 ID
     * @param userId 顾客用户 ID
     * @param quantity 目标数量
     * @return 实际更新行数
     */
    int updateQuantityById(long cartItemId, long userId, int quantity) {
        return jdbcClient
                .sql(
                        """
                        UPDATE cart_item
                           SET quantity = :quantity,
                               updated_at = NOW()
                         WHERE cart_item_id = :cartItemId
                           AND user_id = :userId
                        """)
                .param("quantity", quantity)
                .param("cartItemId", cartItemId)
                .param("userId", userId)
                .update();
    }

    /**
     * 按购物车行 ID 与顾客身份删除一行。
     *
     * @param cartItemId 购物车行 ID
     * @param userId 顾客用户 ID
     * @return 实际删除行数
     */
    int deleteOwnedItem(long cartItemId, long userId) {
        return jdbcClient
                .sql(
                        """
                        DELETE FROM cart_item
                         WHERE cart_item_id = :cartItemId
                           AND user_id = :userId
                        """)
                .param("cartItemId", cartItemId)
                .param("userId", userId)
                .update();
    }

    /**
     * 查询当前顾客在指定门店的购物车明细行，包含菜品描述、图片与当前可售状态。
     *
     * @param userId 顾客用户 ID
     * @param storeId 门店 ID
     * @param forUpdate 为 {@code true} 时对查询行加锁，供结算事务串行化同一顾客的并发锁单
     * @return 按加入顺序排列的购物车明细行
     */
    List<CartItemRow> findStoreCartRows(long userId, long storeId, boolean forUpdate) {
        String sql =
                """
                SELECT c.cart_item_id,
                       c.item_id,
                       mi.name AS item_name,
                       mi.description,
                       mi.image_url,
                       mi.price AS unit_price,
                       mi.is_available,
                       c.quantity
                  FROM cart_item c
                  JOIN menu_item mi ON mi.item_id = c.item_id
                  JOIN menu_category mc ON mc.category_id = mi.category_id
                 WHERE c.user_id = :userId
                   AND mc.store_id = :storeId
                 ORDER BY c.created_at, c.cart_item_id
                """;
        if (forUpdate) {
            sql += " FOR UPDATE";
        }
        return jdbcClient
                .sql(sql)
                .param("userId", userId)
                .param("storeId", storeId)
                .query((resultSet, rowNumber) -> mapCartItemRow(resultSet))
                .list();
    }

    /** {@inheritDoc} */
    @Override
    public List<CartLine> loadStoreCart(long userId, long storeId) {
        return toCartLines(findStoreCartRows(userId, storeId, false));
    }

    /** {@inheritDoc} */
    @Override
    public List<CartLine> loadStoreCartForUpdate(long userId, long storeId) {
        return toCartLines(findStoreCartRows(userId, storeId, true));
    }

    /** {@inheritDoc} */
    @Override
    public int removeStoreCartItems(long userId, long storeId) {
        return jdbcClient
                .sql(
                        """
                        DELETE FROM cart_item
                         WHERE user_id = :userId
                           AND item_id IN (
                               SELECT mi.item_id
                                 FROM menu_item mi
                                 JOIN menu_category mc ON mc.category_id = mi.category_id
                                WHERE mc.store_id = :storeId
                           )
                        """)
                .param("userId", userId)
                .param("storeId", storeId)
                .update();
    }

    private static List<CartLine> toCartLines(List<CartItemRow> rows) {
        return rows.stream()
                .map(row -> new CartLine(
                        row.cartItemId(),
                        row.itemId(),
                        row.itemName(),
                        row.unitPrice(),
                        row.quantity(),
                        row.available()))
                .toList();
    }

    private static CartItemRow mapCartItemRow(ResultSet resultSet) throws SQLException {
        return new CartItemRow(
                resultSet.getLong("cart_item_id"),
                resultSet.getLong("item_id"),
                resultSet.getString("item_name"),
                resultSet.getString("description"),
                resultSet.getString("image_url"),
                resultSet.getBigDecimal("unit_price"),
                resultSet.getInt("quantity"),
                resultSet.getBoolean("is_available"));
    }

    /**
     * 门店引用，仅用于购物车快照展示。
     *
     * @param storeId 门店 ID
     * @param name 门店名称
     * @param open 门店是否营业
     */
    record StoreRef(long storeId, String name, boolean open) {}

    /**
     * 菜品归属与可售状态。
     *
     * @param itemId 菜品 ID
     * @param storeId 菜品所属门店 ID
     * @param available 菜品是否可售
     */
    record ItemTarget(long itemId, long storeId, boolean available) {}

    /**
     * 购物车明细行查询结果。
     *
     * @param cartItemId 购物车行 ID
     * @param itemId 菜品 ID
     * @param itemName 菜品名称
     * @param description 菜品描述；可为 {@code null}
     * @param imageUrl 菜品图片地址；可为 {@code null}
     * @param unitPrice 菜品当前单价
     * @param quantity 加购数量
     * @param available 菜品当前是否可售
     */
    record CartItemRow(
            long cartItemId,
            long itemId,
            String itemName,
            String description,
            String imageUrl,
            BigDecimal unitPrice,
            int quantity,
            boolean available) {}
}
