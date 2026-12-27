package com.quickbite.modules.order.internal;

import java.math.BigDecimal;

/**
 * 门店菜单中的菜品条目。
 *
 * @param itemId 菜品 ID
 * @param categoryId 所属分类 ID
 * @param name 菜品名称
 * @param description 菜品描述；未填写时为 {@code null}
 * @param price 菜品单价
 * @param imageUrl 菜品图片地址；未上传时为 {@code null}
 * @param isAvailable 菜品当前是否可售
 */
public record MenuItemView(
        long itemId,
        long categoryId,
        String name,
        String description,
        BigDecimal price,
        String imageUrl,
        boolean isAvailable) {}
