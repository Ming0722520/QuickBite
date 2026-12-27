package com.quickbite.modules.order.internal;

import java.util.List;

/**
 * 首页门店搜索响应：可选城市列表与命中门店列表。
 *
 * @param cities 当前平台已入驻门店覆盖的城市列表，供筛选下拉框展示
 * @param stores 命中筛选条件的门店，营业中优先
 */
public record StoreSearchView(List<String> cities, List<StoreSummaryView> stores) {}
