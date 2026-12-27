/*
 * 测试数据：
 * - 会话顾客固定为 user_id=7。
 * - 订单 501 为待支付订单：门店 1 "Jade Garden"，1 份 "Kung Pao Chicken"（32.00）。
 * - 收银台付款请求 paymentMethod=CARD；取消请求无请求体。
 *
 * 期望结果：
 * - POST /api/orders 返回 201 与统一成功信封，data.status=PENDING_PAYMENT。
 * - GET /api/orders 复用成员三顾客订单摘要服务；GET /api/orders/checkout-preview、GET /api/orders/501 返回 200。
 * - POST /api/orders/501/pay 与 /cancel 分别返回 PAID 与 CANCELLED 快照。
 * - 403、409 与畸形请求分别映射为对应 HTTP 状态和错误信封。
 * - 未登录访问订单一律返回 401 错误信封且不触碰订单服务。
 *
 * 测试过程：
 * 1. 通过 @WebMvcTest 只加载 OrderController 与 Spring MVC 基础设施。
 * 2. 模拟 AuthService、CustomerOrderService、OrderService 与 OrderStateService。
 * 3. 使用 MockMvc 发请求并断言状态码、信封字段及服务调用参数。
 */
package com.quickbite.modules.order.internal;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.quickbite.modules.auth.AuthService;
import com.quickbite.modules.auth.internal.AuthException;
import com.quickbite.modules.order.OrderDetail;
import com.quickbite.modules.order.OrderLine;
import com.quickbite.modules.order.OrderStateService;
import com.quickbite.modules.order.OrderStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * 验证顾客订单接口路由映射、统一响应信封与错误码转换。
 */
@WebMvcTest(OrderController.class)
class OrderControllerTest {

    private static final long CUSTOMER_ID = 7L;
    private static final long ORDER_ID = 501L;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AuthService authService;

    @MockitoBean
    private CustomerOrderService customerOrderService;

    @MockitoBean
    private OrderService orderService;

    @MockitoBean
    private OrderStateService orderStateService;

    @BeforeEach
    void setUpAuthentication() {
        when(authService.requireCustomerId(any())).thenReturn(CUSTOMER_ID);
    }

    /** 未登录访问订单列表必须返回 401 错误信封且不触碰订单服务。 */
    @Test
    void mapsAuthenticationFailureTo401Envelope() throws Exception {
        when(authService.requireCustomerId(any())).thenThrow(AuthException.unauthorized("Login is required."));

        mockMvc.perform(get("/api/orders"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.code").value(40100))
                .andExpect(jsonPath("$.message").value("Login is required."));

        verifyNoInteractions(customerOrderService, orderService, orderStateService);
    }

    /** 已登录顾客必须获得成员三订单摘要服务返回的订单列表。 */
    @Test
    void listsOrdersForCurrentCustomer() throws Exception {
        CustomerOrderSummaryView summary = new CustomerOrderSummaryView(
                1010L,
                1L,
                "QuickBite Central Kitchen",
                OrderStatus.READY,
                new BigDecimal("50.00"),
                2L,
                "88 West Nanjing Road, Apt 602, Shanghai",
                Instant.parse("2026-12-27T04:59:00Z"),
                Instant.parse("2026-12-27T04:55:00Z"),
                Instant.parse("2026-12-27T05:00:00Z"));
        when(customerOrderService.listOrders(CUSTOMER_ID)).thenReturn(List.of(summary));

        mockMvc.perform(get("/api/orders"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data[0].orderId").value(1010))
                .andExpect(jsonPath("$.data[0].status").value("READY"))
                .andExpect(jsonPath("$.data[0].itemCount").value(2));

        verify(customerOrderService).listOrders(CUSTOMER_ID);
    }

    /** 锁单接口必须返回 201 与待支付订单快照。 */
    @Test
    void createsPendingPaymentOrderWith201() throws Exception {
        when(orderService.createOrder(CUSTOMER_ID, new CreateOrderRequest(1L, 5L, "No peanuts")))
                .thenReturn(order(OrderStatus.PENDING_PAYMENT, null));

        mockMvc.perform(post("/api/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"storeId\":1,\"addressId\":5,\"remark\":\"No peanuts\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.orderId").value(501))
                .andExpect(jsonPath("$.data.status").value("PENDING_PAYMENT"))
                .andExpect(jsonPath("$.data.payable").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.data.items[0].itemName").value("Kung Pao Chicken"))
                .andExpect(jsonPath("$.data.items[0].lineTotal").value(32.00));

        verify(orderService).createOrder(CUSTOMER_ID, new CreateOrderRequest(1L, 5L, "No peanuts"));
    }

    /** 单张订单详情查询必须返回统一成功信封。 */
    @Test
    void getsOrderDetail() throws Exception {
        OrderDetail paid = order(OrderStatus.PAID, "CARD");
        when(orderService.getOrder(CUSTOMER_ID, ORDER_ID)).thenReturn(paid);

        mockMvc.perform(get("/api/orders/501"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.orderId").value(501))
                .andExpect(jsonPath("$.data.status").value("PAID"))
                .andExpect(jsonPath("$.data.storeName").value("Jade Garden"))
                .andExpect(jsonPath("$.data.paymentMethod").value("CARD"))
                .andExpect(jsonPath("$.data.contactName").value("Taylor Xu"));

        verify(orderService).getOrder(CUSTOMER_ID, ORDER_ID);
    }

    /** 结算确认预览必须返回本店购物车、金额与地址选项。 */
    @Test
    void returnsCheckoutPreview() throws Exception {
        CheckoutPreviewView preview = new CheckoutPreviewView(
                1L,
                "Jade Garden",
                true,
                "Shanghai",
                "12 Tianhe Road",
                "10:00-22:00",
                List.of(new CheckoutItemView(
                        11L, 1L, "Kung Pao Chicken", new BigDecimal("32.00"), 1, new BigDecimal("32.00"), true)),
                1,
                new BigDecimal("32.00"),
                false,
                List.of(new AddressOptionView(
                        5L, "Home", "Taylor Xu", "13800001006", "Shanghai", "88 West Nanjing Road, Apt 602", true)),
                5L);
        when(orderService.getCheckoutPreview(CUSTOMER_ID, 1L)).thenReturn(preview);

        mockMvc.perform(get("/api/orders/checkout-preview").param("storeId", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.storeName").value("Jade Garden"))
                .andExpect(jsonPath("$.data.totalAmount").value(32.00))
                .andExpect(jsonPath("$.data.addresses[0].addressId").value(5))
                .andExpect(jsonPath("$.data.defaultAddressId").value(5));

        verify(orderService).getCheckoutPreview(CUSTOMER_ID, 1L);
    }

    /** 收银台付款与取消接口必须转发请求并返回新状态快照。 */
    @Test
    void paysAndCancelsOrder() throws Exception {
        when(orderStateService.payOrder(CUSTOMER_ID, ORDER_ID, "CARD")).thenReturn(order(OrderStatus.PAID, "CARD"));
        when(orderStateService.cancelOrder(CUSTOMER_ID, ORDER_ID)).thenReturn(order(OrderStatus.CANCELLED, null));

        mockMvc.perform(post("/api/orders/501/pay")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"paymentMethod\":\"CARD\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.status").value("PAID"))
                .andExpect(jsonPath("$.data.paymentMethod").value("CARD"));

        mockMvc.perform(post("/api/orders/501/cancel"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CANCELLED"));

        verify(orderStateService).payOrder(CUSTOMER_ID, ORDER_ID, "CARD");
        verify(orderStateService).cancelOrder(CUSTOMER_ID, ORDER_ID);
    }

    /** 越权访问必须映射为 403，状态冲突映射为 409。 */
    @Test
    void mapsBusinessExceptionsToErrorEnvelopes() throws Exception {
        when(orderStateService.payOrder(CUSTOMER_ID, 502L, "CARD"))
                .thenThrow(OrderException.forbidden("Order access denied."));
        when(orderService.createOrder(CUSTOMER_ID, new CreateOrderRequest(1L, 5L, null)))
                .thenThrow(OrderException.conflict("Cart is empty for this store."));

        mockMvc.perform(post("/api/orders/502/pay")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"paymentMethod\":\"CARD\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(40300))
                .andExpect(jsonPath("$.message").value("Order access denied."));

        mockMvc.perform(post("/api/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"storeId\":1,\"addressId\":5}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(40900))
                .andExpect(jsonPath("$.message").value("Cart is empty for this store."));
    }

    /** 缺失 storeId、非法订单 ID 或畸形 JSON 必须返回 400 错误信封。 */
    @Test
    void mapsMalformedRequestsTo400Envelope() throws Exception {
        mockMvc.perform(get("/api/orders/checkout-preview"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40000));

        mockMvc.perform(get("/api/orders/not-a-number"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40000));

        mockMvc.perform(post("/api/orders/501/pay")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{bad"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40000));
    }

    private static OrderDetail order(OrderStatus status, String paymentMethod) {
        Instant createdAt = Instant.parse("2026-12-20T04:00:00Z");
        return new OrderDetail(
                ORDER_ID,
                1L,
                "Jade Garden",
                status,
                "Taylor Xu",
                "13800001006",
                "88 West Nanjing Road, Apt 602, Shanghai",
                "No peanuts",
                new BigDecimal("32.00"),
                paymentMethod,
                paymentMethod == null ? null : createdAt.plusSeconds(60),
                createdAt,
                createdAt.plusSeconds(60),
                List.of(new OrderLine(1L, "Kung Pao Chicken", new BigDecimal("32.00"), 1, new BigDecimal("32.00"))));
    }
}
