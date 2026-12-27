package com.quickbite.modules.order.internal;

import java.util.List;

/**
 * 门店点餐页快照：门店资料与按分类组织的菜单。
 *
 * @param store 门店公开资料
 * @param categories 门店分类及其菜品，按 {@code sort_order} 与分类 ID 排序
 */
public record StoreMenuView(StoreProfileView store, List<MenuCategoryView> categories) {}
