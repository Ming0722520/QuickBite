/*
 * 测试数据：
 * - 当前顾客 1 的订单 1010 状态 READY、总额 50.00、菜品总件数 2、门店 QuickBite Central Kitchen。
 * - AuthService 与 CustomerOrderService 使用 Mockito 替身。
 * - 未登录场景由认证服务抛出 401/40100 AuthException。
 *
 * 期望结果：
 * - GET /api/orders 使用 Session 顾客 ID 并返回 200 与订单列表信封。
 * - 未登录返回 401/40100 JSON 错误信封，且不访问订单服务。
 * - 共运行 2 个测试，期望 2 个通过。
 *
 * 测试过程：
 * 1. 通过 @WebMvcTest 只加载 OrderController 与 Spring MVC。
 * 2. 模拟会话用户、订单列表与认证异常。
 * 3. 使用 MockMvc 断言 HTTP 状态、字段与统一信封。
 */
package com.quickbite.modules.order.internal;

import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.quickbite.modules.auth.AuthService;
import com.quickbite.modules.auth.internal.AuthException;
import com.quickbite.modules.order.OrderStatus;
import jakarta.servlet.http.HttpSession;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * 验证当前顾客订单列表路由、会话鉴权和统一错误信封。
 */
@WebMvcTest(OrderController.class)
class OrderControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AuthService authService;

    @MockitoBean
    private CustomerOrderService customerOrderService;

    /** 已登录顾客必须获得自己的订单列表。 */
    @Test
    void listsOrdersForCurrentCustomer() throws Exception {
        MockHttpSession session = new MockHttpSession();
        when(authService.requireCustomerId(session)).thenReturn(1L);
        when(customerOrderService.listOrders(1L)).thenReturn(List.of(orderSummary()));

        mockMvc.perform(get("/api/orders").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data[0].orderId").value(1010))
                .andExpect(jsonPath("$.data[0].storeName").value("QuickBite Central Kitchen"))
                .andExpect(jsonPath("$.data[0].status").value("READY"))
                .andExpect(jsonPath("$.data[0].itemCount").value(2));
    }

    /** 未登录访问订单列表必须返回 401 错误信封。 */
    @Test
    void mapsAuthenticationFailureTo401Envelope() throws Exception {
        when(authService.requireCustomerId(nullable(HttpSession.class)))
                .thenThrow(AuthException.unauthorized("Login is required."));

        mockMvc.perform(get("/api/orders"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.code").value(40100))
                .andExpect(jsonPath("$.message").value("Login is required."));

        verifyNoInteractions(customerOrderService);
    }

    private static CustomerOrderSummaryView orderSummary() {
        Instant now = Instant.parse("2026-12-27T05:00:00Z");
        return new CustomerOrderSummaryView(
                1010L,
                1L,
                "QuickBite Central Kitchen",
                OrderStatus.READY,
                new BigDecimal("50.00"),
                2L,
                "88 West Nanjing Road, Apt 602, Shanghai",
                now.minusSeconds(60),
                now.minusSeconds(120),
                now);
    }
}
