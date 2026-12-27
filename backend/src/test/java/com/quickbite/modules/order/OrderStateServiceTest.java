/*
 * 测试数据：
 * - 订单 501 归属顾客 7、门店 2，当前状态 PENDING_PAYMENT，总额 36.00。
 * - 订单 502 归属其他顾客 99；订单 404 不存在。
 * - 付款方式支持 CARD/WALLET/CASH，大小写不敏感。
 *
 * 期望结果：
 * - 付款条件更新影响一行时返回 PAID 快照，并发布 status=PAID 的 OrderStatusChangedEvent。
 * - 取消条件更新影响一行时返回 CANCELLED 快照，并发布 status=CANCELLED 的事件。
 * - 条件更新未命中（并发已付款/已取消）返回 409 且不发布任何事件。
 * - 非订单所有者返回 403，订单不存在返回 404，非法付款方式返回 400，均不写库不发事件。
 *
 * 测试过程：
 * 1. 使用 Mockito 模拟 OrderRepository 与 ApplicationEventPublisher 并注入 OrderStateService。
 * 2. 构造成功、状态冲突、越权与非法入参场景。
 * 3. 使用 ArgumentCaptor 校验事件字段并核对仓储写方法调用。
 */
package com.quickbite.modules.order;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.quickbite.modules.order.internal.OrderException;
import com.quickbite.modules.order.internal.OrderRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;

/**
 * 验证顾客侧付款与取消未付订单的状态流转、事件发布与越权保护。
 */
@ExtendWith(MockitoExtension.class)
class OrderStateServiceTest {

    private static final long CUSTOMER_ID = 7L;
    private static final long ORDER_ID = 501L;
    private static final long STORE_ID = 2L;

    @Mock
    private OrderRepository orderRepository;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @InjectMocks
    private OrderStateService orderStateService;

    /** 付款成功必须写入规范化付款方式并发布 PAID 事件。 */
    @Test
    void payOrderMarksPaidAndPublishesEvent() {
        stubOwnership(ORDER_ID, CUSTOMER_ID);
        when(orderRepository.markPaid(ORDER_ID, CUSTOMER_ID, "CARD")).thenReturn(true);
        when(orderRepository.findDetail(ORDER_ID)).thenReturn(Optional.of(detail(OrderStatus.PAID, "CARD")));

        OrderDetail result = orderStateService.payOrder(CUSTOMER_ID, ORDER_ID, " card ");

        verify(orderRepository).markPaid(ORDER_ID, CUSTOMER_ID, "CARD");
        assertEquals(OrderStatus.PAID, result.status());
        assertEquals("CARD", result.paymentMethod());
        OrderStatusChangedEvent event = capturedEvent();
        assertEquals(ORDER_ID, event.orderId());
        assertEquals(STORE_ID, event.storeId());
        assertEquals("PAID", event.status());
        assertNotNull(event.occurredAt());
    }

    /** 状态已变化导致条件更新未命中时返回 409 且不发布事件。 */
    @Test
    void payOrderRejectsOrderNotAwaitingPayment() {
        stubOwnership(ORDER_ID, CUSTOMER_ID);
        when(orderRepository.markPaid(ORDER_ID, CUSTOMER_ID, "WALLET")).thenReturn(false);

        OrderException exception =
                assertThrows(OrderException.class, () -> orderStateService.payOrder(CUSTOMER_ID, ORDER_ID, "WALLET"));

        assertEquals(HttpStatus.CONFLICT, exception.status());
        assertEquals(40900, exception.code());
        assertEquals("Order is not awaiting payment.", exception.getMessage());
        verifyNoInteractions(eventPublisher);
        verify(orderRepository, never()).findDetail(ORDER_ID);
    }

    /** 非订单所有者付款必须返回 403 且不执行条件更新。 */
    @Test
    void payOrderRejectsForeignOrder() {
        when(orderRepository.findOwnership(ORDER_ID))
                .thenReturn(
                        Optional.of(new OrderRepository.OrderOwnership(99L, STORE_ID, OrderStatus.PENDING_PAYMENT)));

        OrderException exception =
                assertThrows(OrderException.class, () -> orderStateService.payOrder(CUSTOMER_ID, ORDER_ID, "CARD"));

        assertEquals(HttpStatus.FORBIDDEN, exception.status());
        assertEquals(40300, exception.code());
        verify(orderRepository, never()).markPaid(ORDER_ID, CUSTOMER_ID, "CARD");
        verifyNoInteractions(eventPublisher);
    }

    /** 订单不存在必须返回 404。 */
    @Test
    void payOrderRejectsMissingOrder() {
        when(orderRepository.findOwnership(404L)).thenReturn(Optional.empty());

        OrderException exception =
                assertThrows(OrderException.class, () -> orderStateService.payOrder(CUSTOMER_ID, 404L, "CARD"));

        assertEquals(HttpStatus.NOT_FOUND, exception.status());
        assertEquals(40400, exception.code());
        verifyNoInteractions(eventPublisher);
    }

    /** 不支持的付款方式必须在触达仓储前返回 400。 */
    @Test
    void payOrderRejectsUnsupportedPaymentMethod() {
        OrderException blank =
                assertThrows(OrderException.class, () -> orderStateService.payOrder(CUSTOMER_ID, ORDER_ID, "  "));
        OrderException unsupported =
                assertThrows(OrderException.class, () -> orderStateService.payOrder(CUSTOMER_ID, ORDER_ID, "BITCOIN"));

        assertEquals(HttpStatus.BAD_REQUEST, blank.status());
        assertEquals("paymentMethod is required.", blank.getMessage());
        assertEquals(HttpStatus.BAD_REQUEST, unsupported.status());
        assertEquals("Unsupported payment method.", unsupported.getMessage());
        verifyNoInteractions(orderRepository, eventPublisher);
    }

    /** 取消未付订单必须条件更新为 CANCELLED 并发布事件。 */
    @Test
    void cancelOrderMarksCancelledAndPublishesEvent() {
        stubOwnership(ORDER_ID, CUSTOMER_ID);
        when(orderRepository.markCancelled(ORDER_ID, CUSTOMER_ID)).thenReturn(true);
        when(orderRepository.findDetail(ORDER_ID)).thenReturn(Optional.of(detail(OrderStatus.CANCELLED, null)));

        OrderDetail result = orderStateService.cancelOrder(CUSTOMER_ID, ORDER_ID);

        verify(orderRepository).markCancelled(ORDER_ID, CUSTOMER_ID);
        assertEquals(OrderStatus.CANCELLED, result.status());
        OrderStatusChangedEvent event = capturedEvent();
        assertEquals(ORDER_ID, event.orderId());
        assertEquals(STORE_ID, event.storeId());
        assertEquals("CANCELLED", event.status());
        assertNotNull(event.occurredAt());
    }

    /** 已付款订单无法取消：条件更新未命中返回 409 且不发布事件。 */
    @Test
    void cancelOrderRejectsNonPendingOrder() {
        stubOwnership(ORDER_ID, CUSTOMER_ID);
        when(orderRepository.markCancelled(ORDER_ID, CUSTOMER_ID)).thenReturn(false);

        OrderException exception =
                assertThrows(OrderException.class, () -> orderStateService.cancelOrder(CUSTOMER_ID, ORDER_ID));

        assertEquals(HttpStatus.CONFLICT, exception.status());
        assertEquals("Only unpaid orders can be cancelled.", exception.getMessage());
        verifyNoInteractions(eventPublisher);
    }

    /** 非订单所有者取消必须返回 403。 */
    @Test
    void cancelOrderRejectsForeignOrder() {
        when(orderRepository.findOwnership(ORDER_ID))
                .thenReturn(
                        Optional.of(new OrderRepository.OrderOwnership(99L, STORE_ID, OrderStatus.PENDING_PAYMENT)));

        OrderException exception =
                assertThrows(OrderException.class, () -> orderStateService.cancelOrder(CUSTOMER_ID, ORDER_ID));

        assertEquals(HttpStatus.FORBIDDEN, exception.status());
        verify(orderRepository, never()).markCancelled(ORDER_ID, CUSTOMER_ID);
        verifyNoInteractions(eventPublisher);
    }

    private void stubOwnership(long orderId, long userId) {
        when(orderRepository.findOwnership(orderId))
                .thenReturn(
                        Optional.of(new OrderRepository.OrderOwnership(userId, STORE_ID, OrderStatus.PENDING_PAYMENT)));
    }

    private OrderStatusChangedEvent capturedEvent() {
        ArgumentCaptor<OrderStatusChangedEvent> captor = ArgumentCaptor.forClass(OrderStatusChangedEvent.class);
        verify(eventPublisher).publishEvent(captor.capture());
        return captor.getValue();
    }

    private static OrderDetail detail(OrderStatus status, String paymentMethod) {
        Instant createdAt = Instant.parse("2026-12-20T04:00:00Z");
        return new OrderDetail(
                ORDER_ID,
                STORE_ID,
                "Sichuan House",
                status,
                "Taylor Xu",
                "13800001006",
                "88 West Nanjing Road, Apt 602, Shanghai",
                null,
                new BigDecimal("36.00"),
                paymentMethod,
                paymentMethod == null ? null : createdAt.plusSeconds(30),
                createdAt,
                createdAt.plusSeconds(30),
                List.of(new OrderLine(6L, "Spicy Beef Noodles", new BigDecimal("36.00"), 1, new BigDecimal("36.00"))));
    }
}
