package com.quickbite.modules.order.internal;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 点餐门面只读查询服务：首页门店/菜品搜索与门店菜单浏览。
 */
@Service
public class StorefrontService {

    private static final int MAX_KEYWORD_LENGTH = 80;
    private static final int MAX_MATCHED_DISHES = 3;

    private final StorefrontRepository storefrontRepository;

    /**
     * @param storefrontRepository 点餐门面只读查询仓储
     */
    public StorefrontService(StorefrontRepository storefrontRepository) {
        this.storefrontRepository = storefrontRepository;
    }

    /**
     * 按城市与关键词搜索门店；关键词同时匹配门店资料与可售菜品名称/描述。
     *
     * @param cityText 可选城市筛选
     * @param keywordText 可选关键词
     * @return 城市选项与命中门店
     */
    @Transactional(readOnly = true)
    public StoreSearchView searchStores(String cityText, String keywordText) {
        String city = trimToEmpty(cityText);
        String keyword = trimToEmpty(keywordText);
        if (keyword.length() > MAX_KEYWORD_LENGTH) {
            throw StorefrontException.badRequest("keyword must be at most 80 characters.");
        }
        String keywordLower = keyword.toLowerCase(Locale.ROOT);
        String pattern = "%" + escapeLike(keywordLower) + "%";

        List<StorefrontRepository.StoreRow> rows = storefrontRepository.searchStores(city, keywordLower, pattern);
        Map<Long, List<String>> matchedDishes = new HashMap<>();
        if (!keywordLower.isEmpty() && !rows.isEmpty()) {
            List<Long> storeIds = new ArrayList<>(rows.size());
            for (StorefrontRepository.StoreRow row : rows) {
                storeIds.add(row.storeId());
            }
            for (StorefrontRepository.MatchedDishRow matched :
                    storefrontRepository.findMatchedDishes(storeIds, pattern)) {
                List<String> names = matchedDishes.computeIfAbsent(matched.storeId(), ignored -> new ArrayList<>());
                if (names.size() < MAX_MATCHED_DISHES && !names.contains(matched.name())) {
                    names.add(matched.name());
                }
            }
        }

        List<StoreSummaryView> stores = new ArrayList<>(rows.size());
        for (StorefrontRepository.StoreRow row : rows) {
            stores.add(new StoreSummaryView(
                    row.storeId(),
                    row.name(),
                    row.cuisineType(),
                    row.description(),
                    row.logoUrl(),
                    row.city(),
                    row.address(),
                    row.phone(),
                    row.openingHours(),
                    row.isOpen(),
                    row.availableDishCount(),
                    List.copyOf(matchedDishes.getOrDefault(row.storeId(), List.of()))));
        }
        return new StoreSearchView(storefrontRepository.listCities(), stores);
    }

    /**
     * 查询单门店点餐页所需的门店资料与完整菜单。
     *
     * @param storeId 门店 ID
     * @return 门店资料与按分类组织的菜单
     */
    @Transactional(readOnly = true)
    public StoreMenuView getStoreMenu(long storeId) {
        if (storeId <= 0) {
            throw StorefrontException.badRequest("Invalid storeId.");
        }
        StoreProfileView store = storefrontRepository
                .findStore(storeId)
                .orElseThrow(() -> StorefrontException.notFound("Store not found."));
        return new StoreMenuView(store, storefrontRepository.findCategories(storeId));
    }

    private static String trimToEmpty(String value) {
        return value == null ? "" : value.trim();
    }

    private static String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
