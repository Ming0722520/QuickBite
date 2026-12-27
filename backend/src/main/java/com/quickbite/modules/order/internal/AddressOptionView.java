package com.quickbite.modules.order.internal;

/**
 * 结算确认页可选的顾客收货地址。
 *
 * @param addressId 地址 ID
 * @param label 地址标签，例如 Home、Work
 * @param recipientName 收货人姓名
 * @param recipientPhone 收货人电话
 * @param city 城市
 * @param addressLine 街道门牌
 * @param isDefault 是否为默认地址
 */
public record AddressOptionView(
        long addressId,
        String label,
        String recipientName,
        String recipientPhone,
        String city,
        String addressLine,
        boolean isDefault) {}
