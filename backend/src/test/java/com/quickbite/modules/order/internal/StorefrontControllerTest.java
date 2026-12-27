/*
 * 测试数据：
 * - GET /api/stores?city=Shanghai&keyword=noodle 返回门店 2 "QuickBite Riverside" 及命中菜品。
 * - GET /api/stores/1/menu 返回门店 1 "QuickBite Central Kitchen" 与 "Rice Bowls" 分类。
 * - 门店 99 不存在，由服务层抛出 40400 业务异常。
 *
 * 期望结果：
 * - 门店搜索与菜单接口无需登录即可返回 200 统一成功信封与对应数据字段。
 * - 门店不存在返回 404 错误信封；非数字门店 ID 返回 400 错误信封。
 *
 * 测试过程：
 * 1. 通过 @WebMvcTest 只加载 StorefrontController 与 Spring MVC 基础设施。
 * 2. 模拟 StorefrontService 返回视图或抛出业务异常。
 * 3. 使用 MockMvc 发请求并断言状态码与 JSON 字段。
 */
package com.quickbite.modules.order.internal;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * 验证点餐门面公开只读路由与错误信封转换。
 */
@WebMvcTest(StorefrontController.class)
class StorefrontControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private StorefrontService storefrontService;

    /** 门店搜索接口必须返回城市列表与命中门店。 */
    @Test
    void searchesStores() throws Exception {
        StoreSummaryView store = new StoreSummaryView(
                2L,
                "QuickBite Riverside",
                "Asian fusion",
                "Riverside kitchen serving bowls, noodles, and coffee.",
                "/api/files/stores/quickbite-riverside.jpg",
                "Shanghai",
                "66 Binjiang Avenue, Pudong",
                "021-55501002",
                "10:30-21:30",
                true,
                4,
                List.of("Scallion Noodle Bowl", "Spicy Beef Noodles"));
        when(storefrontService.searchStores("Shanghai", "noodle"))
                .thenReturn(new StoreSearchView(List.of("Shanghai"), List.of(store)));

        mockMvc.perform(get("/api/stores").param("city", "Shanghai").param("keyword", "noodle"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.cities[0]").value("Shanghai"))
                .andExpect(jsonPath("$.data.stores[0].storeId").value(2))
                .andExpect(jsonPath("$.data.stores[0].name").value("QuickBite Riverside"))
                .andExpect(jsonPath("$.data.stores[0].isOpen").value(true))
                .andExpect(jsonPath("$.data.stores[0].availableDishCount").value(4))
                .andExpect(jsonPath("$.data.stores[0].matchedDishes[0]").value("Scallion Noodle Bowl"));
    }

    /** 门店菜单接口必须返回门店资料与分类菜品。 */
    @Test
    void returnsStoreMenu() throws Exception {
        StoreProfileView profile = new StoreProfileView(
                1L,
                "QuickBite Central Kitchen",
                "Chinese",
                "Signature meals and fresh drinks prepared to order.",
                "/api/files/stores/quickbite-central.jpg",
                "Shanghai",
                "18 People Road, Huangpu",
                "021-55501001",
                "10:00-22:00",
                true);
        StoreMenuView menu = new StoreMenuView(
                profile,
                List.of(new MenuCategoryView(
                        7L,
                        1L,
                        "Rice Bowls",
                        1,
                        List.of(new MenuItemView(
                                1L,
                                7L,
                                "Herb Chicken Rice",
                                "Roasted chicken, jasmine rice, and seasonal greens.",
                                new BigDecimal("32.00"),
                                "/api/files/items/herb-chicken-rice.jpg",
                                true)))));
        when(storefrontService.getStoreMenu(1L)).thenReturn(menu);

        mockMvc.perform(get("/api/stores/1/menu"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.store.name").value("QuickBite Central Kitchen"))
                .andExpect(jsonPath("$.data.categories[0].categoryId").value(7))
                .andExpect(jsonPath("$.data.categories[0].parentId").value(1))
                .andExpect(jsonPath("$.data.categories[0].items[0].name").value("Herb Chicken Rice"))
                .andExpect(jsonPath("$.data.categories[0].items[0].price").value(32.00));
    }

    /** 不存在的门店必须返回 404 错误信封，非法路径参数返回 400。 */
    @Test
    void mapsStorefrontErrorsToEnvelopes() throws Exception {
        when(storefrontService.getStoreMenu(99L)).thenThrow(StorefrontException.notFound("Store not found."));

        mockMvc.perform(get("/api/stores/99/menu"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(40400))
                .andExpect(jsonPath("$.message").value("Store not found."));

        mockMvc.perform(get("/api/stores/abc/menu"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40000));
    }
}
