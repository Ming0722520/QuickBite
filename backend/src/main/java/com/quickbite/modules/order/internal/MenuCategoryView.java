package com.quickbite.modules.order.internal;

import java.util.List;

/**
 * 门店菜单分类节点，通过 {@code parentId} 表达两级分类自关联。
 *
 * @param categoryId 分类 ID
 * @param parentId 父分类 ID；一级分类为 {@code null}
 * @param name 分类名称
 * @param sortOrder 排序序号，从 0 开始，越小越靠前
 * @param items 直接挂在该分类下的菜品
 */
public record MenuCategoryView(long categoryId, Long parentId, String name, int sortOrder, List<MenuItemView> items) {}
