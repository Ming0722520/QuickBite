package com.quickbite.modules.order;

import com.quickbite.modules.order.internal.OrderException;
import com.quickbite.modules.order.internal.OrderRepository;
import java.time.Instant;
import java.util.Locale;
import java.util.Set;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 订单状态机中由顾客侧驱动的状态流转统一入口：收银台付款与取消未付订单。
 *
 * <p>负责 {@code PENDING_PAYMENT -> PAID} 与 {@code PENDING_PAYMENT -> CANCELLED}
 * 两条条件更新；更新成功后在同一事务内发布 {@link OrderStatusChangedEvent}，
 * 由 SSE 通知监听器在事务提交后推送刷新信号。本服务不直接依赖 {@code SseHub}。
 */
@Service
public class OrderStateService {

    private static final Set<String> SUPPORTED_PAYMENT_METHODS = Set.of("CARD", "WALLET", "CASH");

    private final OrderRepository orderRepository;
    private final ApplicationEventPublisher eventPublisher;

    /**
     * @param orderRepository 订单持久化仓储
     * @param eventPublisher 领域事件发布器
     */
    public OrderStateService(OrderRepository orderRepository, ApplicationEventPublisher eventPublisher) {
        this.orderRepository = orderRepository;
        this.eventPublisher = eventPublisher;
    }

    /**
     * 收银台付款：将当前顾客的未支付订单条件推进为 {@code PAID}，写入付款方式与付款时间。
     *
     * @param customerId 当前顾客用户 ID
     * @param orderId 订单 ID
     * @param paymentMethod 付款方式，仅支持 {@code CARD}、{@code WALLET}、{@code CASH}
     * @return 付款后的订单快照
     */
    @Transactional
    public OrderDetail payOrder(long customerId, long orderId, String paymentMethod) {
        requirePositiveId(customerId, "customerId");
        requirePositiveId(orderId, "orderId");
        String normalizedMethod = normalizePaymentMethod(paymentMethod);
        OrderRepository.OrderOwnership ownership = requireOwnership(customerId, orderId);
        if (!orderRepository.markPaid(orderId, customerId, normalizedMethod)) {
            throw OrderException.conflict("Order is not awaiting payment.");
        }
        eventPublisher.publishEvent(
                new OrderStatusChangedEvent(orderId, ownership.storeId(), OrderStatus.PAID.name(), Instant.now()));
        return requireDetail(orderId);
    }

    /**
     * 取消未付订单：将当前顾客的 {@code PENDING_PAYMENT} 订单条件推进为 {@code CANCELLED}。
     *
     * @param customerId 当前顾客用户 ID
     * @param orderId 订单 ID
     * @return 取消后的订单快照
     */
    @Transactional
    public OrderDetail cancelOrder(long customerId, long orderId) {
        requirePositiveId(customerId, "customerId");
        requirePositiveId(orderId, "orderId");
        OrderRepository.OrderOwnership ownership = requireOwnership(customerId, orderId);
        if (!orderRepository.markCancelled(orderId, customerId)) {
            throw OrderException.conflict("Only unpaid orders can be cancelled.");
        }
        eventPublisher.publishEvent(
                new OrderStatusChangedEvent(orderId, ownership.storeId(), OrderStatus.CANCELLED.name(), Instant.now()));
        return requireDetail(orderId);
    }

    private OrderRepository.OrderOwnership requireOwnership(long customerId, long orderId) {
        OrderRepository.OrderOwnership ownership =
                orderRepository.findOwnership(orderId).orElseThrow(() -> OrderException.notFound("Order not found."));
        if (ownership.userId() != customerId) {
            throw OrderException.forbidden("Order access denied.");
        }
        return ownership;
    }

    private OrderDetail requireDetail(long orderId) {
        return orderRepository
                .findDetail(orderId)
                .orElseThrow(() -> new IllegalStateException("Committed order snapshot was not found: " + orderId));
    }

    private static String normalizePaymentMethod(String paymentMethod) {
        if (paymentMethod == null || paymentMethod.isBlank()) {
            throw OrderException.badRequest("paymentMethod is required.");
        }
        String normalized = paymentMethod.trim().toUpperCase(Locale.ROOT);
        if (!SUPPORTED_PAYMENT_METHODS.contains(normalized)) {
            throw OrderException.badRequest("Unsupported payment method.");
        }
        return normalized;
    }

    private static void requirePositiveId(long value, String parameterName) {
        if (value <= 0) {
            throw OrderException.badRequest("Invalid " + parameterName + ".");
        }
    }
}
