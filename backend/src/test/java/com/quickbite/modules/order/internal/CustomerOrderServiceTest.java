/*
 * 测试数据：
 * - 顾客 1 的查询结果固定包含订单 1010（READY）与订单 1014（CANCELLED）。
 * - 非法用户 ID 使用 0。
 *
 * 期望结果：
 * - 合法用户查询原样返回仓储结果，并传入正确的用户 ID。
 * - 非法用户 ID 在访问仓储前返回 400/40000。
 * - 共运行 2 个测试，期望 2 个通过。
 *
 * 测试过程：
 * 1. 使用 Mockito 构造 CustomerOrderRepository 替身。
 * 2. 调用 CustomerOrderService.listOrders，断言返回值与参数校验。
 * 3. 纯单元测试，不启动 Spring 上下文，不连接 MySQL。
 */
package com.quickbite.modules.order.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.quickbite.modules.order.OrderStatus;
import com.quickbite.platform.api.ApiException;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

/**
 * 验证顾客订单列表查询服务的参数校验与仓储委托。
 */
@ExtendWith(MockitoExtension.class)
class CustomerOrderServiceTest {

    @Mock
    private CustomerOrderRepository customerOrderRepository;

    private CustomerOrderService customerOrderService;

    /** 初始化使用替身仓储的顾客订单服务。 */
    @BeforeEach
    void setUp() {
        customerOrderService = new CustomerOrderService(customerOrderRepository);
    }

    /** 合法顾客查询必须返回仓储给出的订单列表。 */
    @Test
    void returnsOrdersForCustomer() {
        List<CustomerOrderSummaryView> expected = List.of(summary(1010L, OrderStatus.READY));
        when(customerOrderRepository.listByUser(1L)).thenReturn(expected);

        List<CustomerOrderSummaryView> result = customerOrderService.listOrders(1L);

        assertSame(expected, result);
        verify(customerOrderRepository).listByUser(1L);
    }

    /** 非法用户 ID 必须在访问仓储前返回 400。 */
    @Test
    void rejectsInvalidUserIdBeforeQuery() {
        ApiException exception = assertThrows(ApiException.class, () -> customerOrderService.listOrders(0L));

        assertEquals(HttpStatus.BAD_REQUEST, exception.status());
        assertEquals(40000, exception.code());
        verifyNoInteractions(customerOrderRepository);
    }

    private static CustomerOrderSummaryView summary(long orderId, OrderStatus status) {
        Instant now = Instant.parse("2026-12-27T05:00:00Z");
        return new CustomerOrderSummaryView(
                orderId,
                1L,
                "QuickBite Central Kitchen",
                status,
                new BigDecimal("50.00"),
                2L,
                "88 West Nanjing Road, Apt 602, Shanghai",
                now.minusSeconds(60),
                now.minusSeconds(120),
                now);
    }
}
