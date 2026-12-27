package com.quickbite.modules.cart;

import java.util.List;

/**
 * 购物车模块对外暴露的结算端口，供订单锁单事务在同一本地事务内读取并清空门店购物车。
 *
 * <p>确保 {@code cart_item} 表的全部写操作均封装在 {@code modules.cart} 归属模块内部，
 * 订单模块不直接执行任何 {@code cart_item} 写表 SQL。
 */
public interface CartSettlementPort {

    /**
     * 读取当前顾客在指定门店的非锁定购物车行，用于结算确认页预览。
     *
     * @param userId 顾客用户 ID
     * @param storeId 门店 ID
     * @return 按加入顺序排列的门店购物车行；购物车为空时返回空列表
     */
    List<CartLine> loadStoreCart(long userId, long storeId);

    /**
     * 以行锁读取当前顾客在指定门店的购物车行，用于锁单事务防止并发重复结算。
     *
     * @param userId 顾客用户 ID
     * @param storeId 门店 ID
     * @return 已加锁的门店购物车行；购物车为空时返回空列表
     */
    List<CartLine> loadStoreCartForUpdate(long userId, long storeId);

    /**
     * 删除当前顾客在指定门店的全部购物车行。
     *
     * @param userId 顾客用户 ID
     * @param storeId 门店 ID
     * @return 实际删除的购物车行数
     */
    int removeStoreCartItems(long userId, long storeId);
}
