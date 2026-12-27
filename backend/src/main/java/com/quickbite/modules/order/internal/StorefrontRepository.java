package com.quickbite.modules.order.internal;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * 点餐门面（首页门店/菜品搜索与门店菜单）只读查询仓储。
 *
 * <p>仅读取 {@code store}、{@code menu_category}、{@code menu_item}，不写入任何归属模块的表；
 * 关键词搜索对菜品命中使用 {@code EXISTS} 半连接，避免多表 {@code LEFT JOIN} 产生重复行。
 */
@Repository
public class StorefrontRepository {

    private final JdbcClient jdbcClient;

    /**
     * @param jdbcClient 显式 SQL 客户端
     */
    public StorefrontRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /**
     * 查询平台已入驻门店覆盖的城市列表。
     *
     * @return 去重并升序排列的城市列表
     */
    List<String> listCities() {
        return jdbcClient
                .sql(
                        """
                        SELECT DISTINCT city
                          FROM store
                         ORDER BY city
                        """)
                .query(String.class)
                .list();
    }

    /**
     * 按城市与关键词搜索门店：关键词命中门店名称、菜系、简介，或经 {@code EXISTS}
     * 命中该门店任一可售菜品的名称或描述。
     *
     * @param city 城市精确筛选；空串表示不限
     * @param keyword 已转小写并去空白的搜索词；空串表示不限
     * @param pattern 已转义的 LIKE 模式；关键词为空时为空串
     * @return 营业中优先、按门店 ID 升序排列的门店行
     */
    List<StoreRow> searchStores(String city, String keyword, String pattern) {
        return jdbcClient
                .sql(
                        """
                        SELECT s.store_id,
                               s.name,
                               s.cuisine_type,
                               s.description,
                               s.logo_url,
                               s.city,
                               s.address,
                               s.phone,
                               s.opening_hours,
                               s.is_open,
                               (SELECT COUNT(*)
                                  FROM menu_item mi
                                  JOIN menu_category mc ON mc.category_id = mi.category_id
                                 WHERE mc.store_id = s.store_id
                                   AND mi.is_available = 1) AS available_dish_count
                          FROM store s
                         WHERE (:city = '' OR s.city = :city)
                           AND (
                               :keyword = ''
                               OR LOWER(s.name) LIKE :pattern
                               OR LOWER(COALESCE(s.cuisine_type, '')) LIKE :pattern
                               OR LOWER(COALESCE(s.description, '')) LIKE :pattern
                               OR EXISTS (
                                   SELECT 1
                                     FROM menu_item mi
                                     JOIN menu_category mc ON mc.category_id = mi.category_id
                                    WHERE mc.store_id = s.store_id
                                      AND mi.is_available = 1
                                      AND (
                                          LOWER(mi.name) LIKE :pattern
                                          OR LOWER(COALESCE(mi.description, '')) LIKE :pattern
                                      )
                               )
                           )
                         ORDER BY s.is_open DESC, s.store_id
                        """)
                .param("city", city)
                .param("keyword", keyword)
                .param("pattern", pattern)
                .query((resultSet, rowNumber) -> new StoreRow(
                        resultSet.getLong("store_id"),
                        resultSet.getString("name"),
                        resultSet.getString("cuisine_type"),
                        resultSet.getString("description"),
                        resultSet.getString("logo_url"),
                        resultSet.getString("city"),
                        resultSet.getString("address"),
                        resultSet.getString("phone"),
                        resultSet.getString("opening_hours"),
                        resultSet.getBoolean("is_open"),
                        resultSet.getInt("available_dish_count")))
                .list();
    }

    /**
     * 批量查询命中关键词的可售菜品名称，用于首页搜索结果的高亮提示。
     *
     * @param storeIds 已命中的门店 ID 列表
     * @param pattern 已转义的 LIKE 模式
     * @return 按门店 ID、菜品 ID 排序的命中菜品行
     */
    List<MatchedDishRow> findMatchedDishes(List<Long> storeIds, String pattern) {
        return jdbcClient
                .sql(
                        """
                        SELECT mc.store_id, mi.name
                          FROM menu_item mi
                          JOIN menu_category mc ON mc.category_id = mi.category_id
                         WHERE mc.store_id IN (:storeIds)
                           AND mi.is_available = 1
                           AND (
                               LOWER(mi.name) LIKE :pattern
                               OR LOWER(COALESCE(mi.description, '')) LIKE :pattern
                           )
                         ORDER BY mc.store_id, mi.item_id
                        """)
                .param("storeIds", storeIds)
                .param("pattern", pattern)
                .query((resultSet, rowNumber) ->
                        new MatchedDishRow(resultSet.getLong("store_id"), resultSet.getString("name")))
                .list();
    }

    /**
     * 查询单个门店的公开资料。
     *
     * @param storeId 门店 ID
     * @return 门店存在时返回公开资料
     */
    Optional<StoreProfileView> findStore(long storeId) {
        return jdbcClient
                .sql(
                        """
                        SELECT store_id, name, cuisine_type, description, logo_url, city, address, phone, opening_hours, is_open
                          FROM store
                         WHERE store_id = :storeId
                        """)
                .param("storeId", storeId)
                .query((resultSet, rowNumber) -> new StoreProfileView(
                        resultSet.getLong("store_id"),
                        resultSet.getString("name"),
                        resultSet.getString("cuisine_type"),
                        resultSet.getString("description"),
                        resultSet.getString("logo_url"),
                        resultSet.getString("city"),
                        resultSet.getString("address"),
                        resultSet.getString("phone"),
                        resultSet.getString("opening_hours"),
                        resultSet.getBoolean("is_open")))
                .optional();
    }

    /**
     * 查询门店全部分类及其名下菜品，并组装为带 {@code parentId} 的两级分类列表。
     *
     * @param storeId 门店 ID
     * @return 按 {@code sort_order}、分类 ID 排序的分类列表；分类下无菜品时 {@code items} 为空数组
     */
    List<MenuCategoryView> findCategories(long storeId) {
        List<CategoryRow> categoryRows = jdbcClient
                .sql(
                        """
                        SELECT category_id, parent_id, name, sort_order
                          FROM menu_category
                         WHERE store_id = :storeId
                         ORDER BY sort_order, category_id
                        """)
                .param("storeId", storeId)
                .query((resultSet, rowNumber) -> new CategoryRow(
                        resultSet.getLong("category_id"),
                        resultSet.getObject("parent_id", Long.class),
                        resultSet.getString("name"),
                        resultSet.getInt("sort_order")))
                .list();
        if (categoryRows.isEmpty()) {
            return List.of();
        }

        List<ItemRow> itemRows = jdbcClient
                .sql(
                        """
                        SELECT mi.item_id, mi.category_id, mi.name, mi.description, mi.price, mi.image_url, mi.is_available
                          FROM menu_item mi
                          JOIN menu_category mc ON mc.category_id = mi.category_id
                         WHERE mc.store_id = :storeId
                         ORDER BY mi.category_id, mi.item_id
                        """)
                .param("storeId", storeId)
                .query((resultSet, rowNumber) -> mapItemRow(resultSet))
                .list();

        Map<Long, List<MenuItemView>> itemsByCategory = new LinkedHashMap<>();
        for (ItemRow row : itemRows) {
            itemsByCategory
                    .computeIfAbsent(row.categoryId(), ignored -> new ArrayList<>())
                    .add(row.item());
        }

        List<MenuCategoryView> categories = new ArrayList<>(categoryRows.size());
        for (CategoryRow category : categoryRows) {
            categories.add(new MenuCategoryView(
                    category.categoryId(),
                    category.parentId(),
                    category.name(),
                    category.sortOrder(),
                    List.copyOf(itemsByCategory.getOrDefault(category.categoryId(), List.of()))));
        }
        return categories;
    }

    private static ItemRow mapItemRow(ResultSet resultSet) throws SQLException {
        long categoryId = resultSet.getLong("category_id");
        return new ItemRow(
                categoryId,
                new MenuItemView(
                        resultSet.getLong("item_id"),
                        categoryId,
                        resultSet.getString("name"),
                        resultSet.getString("description"),
                        resultSet.getBigDecimal("price"),
                        resultSet.getString("image_url"),
                        resultSet.getBoolean("is_available")));
    }

    /**
     * 门店搜索行。
     *
     * @param storeId 门店 ID
     * @param name 门店名称
     * @param cuisineType 菜系或品类
     * @param description 门店简介
     * @param logoUrl 门店 Logo 地址
     * @param city 城市
     * @param address 街道地址
     * @param phone 联系电话
     * @param openingHours 营业时间
     * @param isOpen 是否营业中
     * @param availableDishCount 可售菜品数
     */
    record StoreRow(
            long storeId,
            String name,
            String cuisineType,
            String description,
            String logoUrl,
            String city,
            String address,
            String phone,
            String openingHours,
            boolean isOpen,
            int availableDishCount) {}

    /**
     * 命中关键词的菜品行。
     *
     * @param storeId 所属门店 ID
     * @param name 菜品名称
     */
    record MatchedDishRow(long storeId, String name) {}

    private record CategoryRow(long categoryId, Long parentId, String name, int sortOrder) {}

    private record ItemRow(long categoryId, MenuItemView item) {}
}
