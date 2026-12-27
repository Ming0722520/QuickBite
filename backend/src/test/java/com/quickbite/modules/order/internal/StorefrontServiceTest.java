/*
 * 测试数据：
 * - 门店 1 "QuickBite Central Kitchen" 位于 Shanghai，营业中，当前可售菜品 5 个。
 * - 关键词 "noodle" 命中门店 2 的可售菜品 "Scallion Noodle Bowl"、"Spicy Beef Noodles"、"Signature Noodle Trio"、"Noodle Soup" 共 4 个。
 * - 关键词空白时不应触发命中菜品查询。
 *
 * 期望结果：
 * - 搜索请求把关键词转为小写并生成已转义的 LIKE 模式，门店条目附带最多 3 个不重复的命中菜品。
 * - 空白关键词直接返回门店列表与城市列表，命中菜品为空数组。
 * - 关键词超过 80 字符返回 400；菜单查询对不存在门店返回 404，对非正门店 ID 返回 400。
 *
 * 测试过程：
 * 1. 使用 Mockito 模拟 StorefrontRepository 并注入 StorefrontService。
 * 2. 构造搜索与菜单查询场景，断言返回视图字段及仓储调用参数。
 */
package com.quickbite.modules.order.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

/**
 * 验证点餐门面搜索关键词归一化、命中菜品截断与菜单查询规则。
 */
@ExtendWith(MockitoExtension.class)
class StorefrontServiceTest {

    @Mock
    private StorefrontRepository storefrontRepository;

    @InjectMocks
    private StorefrontService storefrontService;

    /** 关键词搜索必须附带去重且最多 3 个的命中菜品。 */
    @Test
    void searchStoresAttachesMatchedDishesCappedAtThree() {
        when(storefrontRepository.searchStores("Shanghai", "noodle", "%noodle%"))
                .thenReturn(List.of(storeRow(2L, "QuickBite Riverside", "Asian fusion", true, 4)));
        when(storefrontRepository.findMatchedDishes(List.of(2L), "%noodle%"))
                .thenReturn(List.of(
                        new StorefrontRepository.MatchedDishRow(2L, "Scallion Noodle Bowl"),
                        new StorefrontRepository.MatchedDishRow(2L, "Scallion Noodle Bowl"),
                        new StorefrontRepository.MatchedDishRow(2L, "Spicy Beef Noodles"),
                        new StorefrontRepository.MatchedDishRow(2L, "Noodle Soup"),
                        new StorefrontRepository.MatchedDishRow(2L, "Noodle Trio")));
        when(storefrontRepository.listCities()).thenReturn(List.of("Guangzhou", "Shanghai"));

        StoreSearchView view = storefrontService.searchStores(" Shanghai ", "  NoOdLe ");

        assertEquals(List.of("Guangzhou", "Shanghai"), view.cities());
        assertEquals(1, view.stores().size());
        StoreSummaryView store = view.stores().getFirst();
        assertEquals("QuickBite Riverside", store.name());
        assertEquals(4, store.availableDishCount());
        assertEquals(List.of("Scallion Noodle Bowl", "Spicy Beef Noodles", "Noodle Soup"), store.matchedDishes());
    }

    /** 空白关键词必须跳过命中菜品查询并返回空命中数组。 */
    @Test
    void searchStoresSkipsDishLookupForBlankKeyword() {
        when(storefrontRepository.searchStores("", "", "%%"))
                .thenReturn(List.of(storeRow(1L, "QuickBite Central Kitchen", "Chinese", true, 5)));
        when(storefrontRepository.listCities()).thenReturn(List.of("Shanghai"));

        StoreSearchView view = storefrontService.searchStores(null, "   ");

        verify(storefrontRepository, never())
                .findMatchedDishes(org.mockito.ArgumentMatchers.anyList(), org.mockito.ArgumentMatchers.anyString());
        assertEquals(1, view.stores().size());
        assertTrue(view.stores().getFirst().matchedDishes().isEmpty());
    }

    /** 关键词中的 LIKE 通配符必须转义，避免被当作模式字符。 */
    @Test
    void searchStoresEscapesLikeWildcards() {
        when(storefrontRepository.searchStores("", "50%_off\\", "%50\\%\\_off\\\\%"))
                .thenReturn(List.of());
        when(storefrontRepository.listCities()).thenReturn(List.of());

        StoreSearchView view = storefrontService.searchStores("", "50%_off\\");

        assertTrue(view.stores().isEmpty());
        verify(storefrontRepository).searchStores("", "50%_off\\", "%50\\%\\_off\\\\%");
    }

    /** 超长关键词必须在触达仓储前返回 400。 */
    @Test
    void searchStoresRejectsOverlongKeyword() {
        StorefrontException exception =
                assertThrows(StorefrontException.class, () -> storefrontService.searchStores(null, "a".repeat(81)));

        assertEquals(HttpStatus.BAD_REQUEST, exception.status());
        assertEquals(40000, exception.code());
        verifyNoInteractions(storefrontRepository);
    }

    /** 菜单查询必须返回门店资料与按分类组织的菜品。 */
    @Test
    void getStoreMenuReturnsStoreProfileAndCategories() {
        StoreProfileView store = new StoreProfileView(
                1L,
                "QuickBite Central Kitchen",
                "Chinese",
                "Signature meals",
                "/api/files/stores/central.jpg",
                "Shanghai",
                "18 People Road, Huangpu",
                "021-55501001",
                "10:00-22:00",
                true);
        List<MenuCategoryView> categories = List.of(
                new MenuCategoryView(1L, null, "Mains", 1, List.of()),
                new MenuCategoryView(
                        7L,
                        1L,
                        "Rice Bowls",
                        1,
                        List.of(new MenuItemView(
                                1L, 7L, "Herb Chicken Rice", "Roasted chicken", new BigDecimal("32.00"), null, true))));
        when(storefrontRepository.findStore(1L)).thenReturn(Optional.of(store));
        when(storefrontRepository.findCategories(1L)).thenReturn(categories);

        StoreMenuView menu = storefrontService.getStoreMenu(1L);

        assertEquals("QuickBite Central Kitchen", menu.store().name());
        assertEquals(2, menu.categories().size());
        assertEquals(1L, menu.categories().get(1).parentId());
        assertEquals(
                "Herb Chicken Rice", menu.categories().get(1).items().getFirst().name());
    }

    /** 不存在的门店必须返回 404。 */
    @Test
    void getStoreMenuRejectsMissingStore() {
        when(storefrontRepository.findStore(99L)).thenReturn(Optional.empty());

        StorefrontException exception =
                assertThrows(StorefrontException.class, () -> storefrontService.getStoreMenu(99L));

        assertEquals(HttpStatus.NOT_FOUND, exception.status());
        assertEquals(40400, exception.code());
        verify(storefrontRepository, never()).findCategories(99L);
    }

    /** 非正门店 ID 必须返回 400。 */
    @Test
    void getStoreMenuRejectsNonPositiveStoreId() {
        StorefrontException exception =
                assertThrows(StorefrontException.class, () -> storefrontService.getStoreMenu(0L));

        assertEquals(HttpStatus.BAD_REQUEST, exception.status());
        verifyNoInteractions(storefrontRepository);
    }

    private static StorefrontRepository.StoreRow storeRow(
            long storeId, String name, String cuisineType, boolean open, int availableDishCount) {
        return new StorefrontRepository.StoreRow(
                storeId,
                name,
                cuisineType,
                "Description",
                "/api/files/stores/logo.jpg",
                "Shanghai",
                "66 Binjiang Avenue, Pudong",
                "021-55501002",
                "10:30-21:30",
                open,
                availableDishCount);
    }
}
