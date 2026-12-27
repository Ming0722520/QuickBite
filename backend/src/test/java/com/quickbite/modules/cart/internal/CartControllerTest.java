/*
 * 测试数据：
 * - 会话顾客固定为 user_id=7；门店 1 "Jade Garden" 的购物车含 2 份 "Kung Pao Chicken"（32.00/份）。
 * - 加购请求 itemId=1、quantity=2；改量请求 quantity=3；购物车行 ID 为 11。
 * - 未登录场景由 AuthService 抛出 40100 未认证异常。
 *
 * 期望结果：
 * - GET/POST/PATCH/DELETE 均命中 /api/cart 系列路由并返回 200 统一成功信封。
 * - 响应 data 包含门店快照、明细行、总件数与小计。
 * - 未登录返回 401，畸形 JSON 或缺失 storeId 返回 400 统一错误信封。
 *
 * 测试过程：
 * 1. 通过 @WebMvcTest 只加载 CartController 与 Spring MVC 基础设施。
 * 2. 模拟 AuthService 返回顾客 ID 与 CartService 返回快照或抛出业务异常。
 * 3. 使用 MockMvc 发请求并断言 HTTP 状态、信封字段及服务调用参数。
 */
package com.quickbite.modules.cart.internal;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.quickbite.modules.auth.AuthService;
import com.quickbite.modules.auth.internal.AuthException;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * 验证购物车接口路由映射、统一响应信封与错误码转换。
 */
@WebMvcTest(CartController.class)
class CartControllerTest {

    private static final long CUSTOMER_ID = 7L;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AuthService authService;

    @MockitoBean
    private CartService cartService;

    @BeforeEach
    void setUpAuthentication() {
        when(authService.requireCustomerId(any())).thenReturn(CUSTOMER_ID);
    }

    /** 查询门店购物车必须返回统一成功信封与明细字段。 */
    @Test
    void returnsStoreScopedCart() throws Exception {
        when(cartService.getCart(CUSTOMER_ID, 1L)).thenReturn(cartView(2));

        mockMvc.perform(get("/api/cart").param("storeId", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.message").value("ok"))
                .andExpect(jsonPath("$.data.storeId").value(1))
                .andExpect(jsonPath("$.data.storeName").value("Jade Garden"))
                .andExpect(jsonPath("$.data.totalQuantity").value(2))
                .andExpect(jsonPath("$.data.subtotal").value(64.00))
                .andExpect(jsonPath("$.data.items[0].cartItemId").value(11))
                .andExpect(jsonPath("$.data.items[0].itemName").value("Kung Pao Chicken"))
                .andExpect(jsonPath("$.data.items[0].lineTotal").value(64.00));

        verify(cartService).getCart(CUSTOMER_ID, 1L);
    }

    /** 加购请求必须反序列化为请求体并返回加购后的快照。 */
    @Test
    void addsCartItem() throws Exception {
        when(cartService.addItem(CUSTOMER_ID, new CartItemAddRequest(1L, 2))).thenReturn(cartView(2));

        mockMvc.perform(post("/api/cart/items")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"itemId\":1,\"quantity\":2}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.totalQuantity").value(2));

        verify(cartService).addItem(CUSTOMER_ID, new CartItemAddRequest(1L, 2));
    }

    /** 改量请求必须命中 PATCH 路由。 */
    @Test
    void updatesCartItemQuantity() throws Exception {
        when(cartService.updateItem(CUSTOMER_ID, 11L, new CartItemUpdateRequest(3)))
                .thenReturn(cartView(3));

        mockMvc.perform(patch("/api/cart/items/11")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantity\":3}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalQuantity").value(3));

        verify(cartService).updateItem(CUSTOMER_ID, 11L, new CartItemUpdateRequest(3));
    }

    /** 删除购物车行与清空门店购物车分别命中两个 DELETE 路由。 */
    @Test
    void removesCartItemAndClearsStoreCart() throws Exception {
        when(cartService.removeItem(CUSTOMER_ID, 11L)).thenReturn(cartView(0));
        when(cartService.clearCart(CUSTOMER_ID, 1L)).thenReturn(cartView(0));

        mockMvc.perform(delete("/api/cart/items/11"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalQuantity").value(0));

        mockMvc.perform(delete("/api/cart").param("storeId", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items").isEmpty());

        verify(cartService).removeItem(CUSTOMER_ID, 11L);
        verify(cartService).clearCart(CUSTOMER_ID, 1L);
    }

    /** 业务冲突必须映射为 409 与错误信封。 */
    @Test
    void mapsCartConflictTo409Envelope() throws Exception {
        when(cartService.addItem(CUSTOMER_ID, new CartItemAddRequest(1L, 2)))
                .thenThrow(CartException.conflict("Menu item is not available."));

        mockMvc.perform(post("/api/cart/items")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"itemId\":1,\"quantity\":2}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(40900))
                .andExpect(jsonPath("$.message").value("Menu item is not available."));
    }

    /** 未登录必须返回 401 错误信封。 */
    @Test
    void mapsUnauthenticatedTo401Envelope() throws Exception {
        when(authService.requireCustomerId(any())).thenThrow(AuthException.unauthorized("Authentication required."));

        mockMvc.perform(get("/api/cart").param("storeId", "1"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(40100))
                .andExpect(jsonPath("$.message").value("Authentication required."));
    }

    /** 缺失必填查询参数或畸形 JSON 必须返回 400 错误信封。 */
    @Test
    void mapsMalformedRequestsTo400Envelope() throws Exception {
        mockMvc.perform(get("/api/cart"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40000));

        mockMvc.perform(post("/api/cart/items")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{not-json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40000));
    }

    private static CartView cartView(int quantity) {
        if (quantity == 0) {
            return new CartView(1L, "Jade Garden", true, List.of(), 0, new BigDecimal("0.00"), false);
        }
        BigDecimal lineTotal = new BigDecimal("32.00").multiply(BigDecimal.valueOf(quantity));
        CartItemView item = new CartItemView(
                11L,
                1L,
                "Kung Pao Chicken",
                "Wok-seared chicken with peanuts and dried chilies.",
                "https://cdn.quickbite.test/kung-pao.jpg",
                new BigDecimal("32.00"),
                quantity,
                lineTotal,
                true);
        return new CartView(1L, "Jade Garden", true, List.of(item), quantity, lineTotal, false);
    }
}
