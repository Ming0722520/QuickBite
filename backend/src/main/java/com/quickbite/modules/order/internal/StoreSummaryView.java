package com.quickbite.modules.order.internal;

import java.util.List;

/**
 * 首页门店搜索结果条目。
 *
 * @param storeId 门店 ID
 * @param name 门店名称
 * @param cuisineType 菜系或品类；未填写时为 {@code null}
 * @param description 门店简介；未填写时为 {@code null}
 * @param logoUrl 门店 Logo 地址；未上传时为 {@code null}
 * @param city 门店所在城市
 * @param address 门店街道地址
 * @param phone 门店联系电话
 * @param openingHours 营业时间文案
 * @param isOpen 门店当前是否营业
 * @param availableDishCount 当前可售菜品数
 * @param matchedDishes 关键词命中的可售菜品名称，最多返回 3 个；未按菜品命中时为空数组
 */
public record StoreSummaryView(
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
        int availableDishCount,
        List<String> matchedDishes) {}
