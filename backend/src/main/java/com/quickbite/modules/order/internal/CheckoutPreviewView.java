package com.quickbite.modules.order.internal;

import java.math.BigDecimal;
import java.util.List;

/**
 * 结算确认页只读快照：门店与购物车汇总、可选收货地址与默认地址。
 *
 * @param storeId 门店 ID
 * @param storeName 门店名称
 * @param storeOpen 门店当前是否营业
 * @param storeCity 门店城市
 * @param storeAddress 门店街道地址
 * @param openingHours 营业时间文案
 * @param items 本店购物车行
 * @param totalQuantity 商品总件数
 * @param totalAmount 商品总额，等于各行小计之和
 * @param hasUnavailableItems 是否存在已下架菜品
 * @param addresses 当前顾客的收货地址列表，默认地址优先
 * @param defaultAddressId 建议默认选中的地址 ID；地址簿为空时为 {@code null}
 */
public record CheckoutPreviewView(
        long storeId,
        String storeName,
        boolean storeOpen,
        String storeCity,
        String storeAddress,
        String openingHours,
        List<CheckoutItemView> items,
        int totalQuantity,
        BigDecimal totalAmount,
        boolean hasUnavailableItems,
        List<AddressOptionView> addresses,
        Long defaultAddressId) {}
