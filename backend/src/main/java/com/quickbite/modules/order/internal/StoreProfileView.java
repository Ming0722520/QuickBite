package com.quickbite.modules.order.internal;

/**
 * 门店公开资料，供门店菜单页与门店搜索结果使用。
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
 */
public record StoreProfileView(
        long storeId,
        String name,
        String cuisineType,
        String description,
        String logoUrl,
        String city,
        String address,
        String phone,
        String openingHours,
        boolean isOpen) {}
