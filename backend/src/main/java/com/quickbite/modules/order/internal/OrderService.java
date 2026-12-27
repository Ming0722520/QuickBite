package com.quickbite.modules.order.internal;

import com.quickbite.modules.cart.CartLine;
import com.quickbite.modules.cart.CartSettlementPort;
import com.quickbite.modules.order.OrderDetail;
import com.quickbite.modules.order.OrderStatus;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 顾客订单锁单事务、订单历史查询与结算确认页只读预览服务。
 *
 * <p>锁单在一个本地事务内完成：校验门店与地址、加锁读取本店购物车行、写入待支付订单
 * 主记录与菜品名称/单价/收货信息快照，并清空该门店购物车行；任何一步失败整体回滚。
 */
@Service
public class OrderService {

    private static final int MAX_REMARK_LENGTH = 255;

    private final OrderRepository orderRepository;
    private final CartSettlementPort cartSettlementPort;

    /**
     * @param orderRepository 订单持久化仓储
     * @param cartSettlementPort 购物车结算端口
     */
    public OrderService(OrderRepository orderRepository, CartSettlementPort cartSettlementPort) {
        this.orderRepository = orderRepository;
        this.cartSettlementPort = cartSettlementPort;
    }

    /**
     * 确认页锁单：在同一事务内写入 {@code orders[PENDING_PAYMENT]}、{@code order_item}
     * 快照并清空当前门店购物车。
     *
     * @param customerId 当前顾客用户 ID
     * @param request 锁单请求
     * @return 新订单的完整快照
     */
    @Transactional
    public OrderDetail createOrder(long customerId, CreateOrderRequest request) {
        requirePositiveId(customerId, "customerId");
        if (request == null) {
            throw OrderException.badRequest("Order request is required.");
        }
        if (request.storeId() == null || request.storeId() <= 0) {
            throw OrderException.badRequest("storeId is required.");
        }
        if (request.addressId() == null || request.addressId() <= 0) {
            throw OrderException.badRequest("addressId is required.");
        }
        long storeId = request.storeId();
        long addressId = request.addressId();
        String remark = normalizeRemark(request.remark());

        OrderRepository.StoreCheckoutInfo store =
                orderRepository.findStore(storeId).orElseThrow(() -> OrderException.notFound("Store not found."));
        if (!store.open()) {
            throw OrderException.conflict("Store is currently closed.");
        }

        List<CartLine> lines = cartSettlementPort.loadStoreCartForUpdate(customerId, storeId);
        if (lines.isEmpty()) {
            throw OrderException.conflict("Cart is empty for this store.");
        }
        for (CartLine line : lines) {
            if (!line.available()) {
                throw OrderException.conflict("Some items are no longer available.");
            }
        }

        OrderRepository.AddressSnapshot address = orderRepository
                .findAddress(customerId, addressId)
                .orElseThrow(() -> OrderException.notFound("Address not found."));
        String deliveryAddress = address.addressLine() + ", " + address.city();

        BigDecimal totalAmount = BigDecimal.ZERO.setScale(2, RoundingMode.UNNECESSARY);
        for (CartLine line : lines) {
            totalAmount = totalAmount.add(lineTotal(line.unitPrice(), line.quantity()));
        }

        long orderId = orderRepository.insertOrder(
                customerId,
                storeId,
                addressId,
                address.recipientName(),
                address.recipientPhone(),
                deliveryAddress,
                remark,
                totalAmount);
        orderRepository.insertOrderItems(orderId, lines);

        int removed = cartSettlementPort.removeStoreCartItems(customerId, storeId);
        if (removed != lines.size()) {
            throw OrderException.conflict("Cart changed during checkout. Please review your cart and try again.");
        }
        return orderRepository
                .findDetail(orderId)
                .orElseThrow(() -> new IllegalStateException("Committed order snapshot was not found: " + orderId));
    }

    /**
     * 查询当前顾客的订单历史，可按状态筛选。
     *
     * @param customerId 当前顾客用户 ID
     * @param statusText 可选状态筛选文本
     * @return 按锁单时间倒序排列的订单快照
     */
    @Transactional(readOnly = true)
    public List<OrderDetail> listOrders(long customerId, String statusText) {
        requirePositiveId(customerId, "customerId");
        return orderRepository.listByUser(customerId, parseStatusFilter(statusText));
    }

    /**
     * 查询当前顾客拥有的一张订单。
     *
     * @param customerId 当前顾客用户 ID
     * @param orderId 订单 ID
     * @return 订单快照
     */
    @Transactional(readOnly = true)
    public OrderDetail getOrder(long customerId, long orderId) {
        requirePositiveId(customerId, "customerId");
        requirePositiveId(orderId, "orderId");
        OrderRepository.OrderOwnership ownership =
                orderRepository.findOwnership(orderId).orElseThrow(() -> OrderException.notFound("Order not found."));
        if (ownership.userId() != customerId) {
            throw OrderException.forbidden("Order access denied.");
        }
        return orderRepository.findDetail(orderId).orElseThrow(() -> OrderException.notFound("Order not found."));
    }

    /**
     * 读取结算确认页所需的本店购物车、金额汇总与顾客收货地址。
     *
     * @param customerId 当前顾客用户 ID
     * @param storeId 门店 ID
     * @return 结算确认页快照
     */
    @Transactional(readOnly = true)
    public CheckoutPreviewView getCheckoutPreview(long customerId, long storeId) {
        requirePositiveId(customerId, "customerId");
        requirePositiveId(storeId, "storeId");
        OrderRepository.StoreCheckoutInfo store =
                orderRepository.findStore(storeId).orElseThrow(() -> OrderException.notFound("Store not found."));

        List<CartLine> lines = cartSettlementPort.loadStoreCart(customerId, storeId);
        List<CheckoutItemView> items = new ArrayList<>(lines.size());
        int totalQuantity = 0;
        BigDecimal totalAmount = BigDecimal.ZERO.setScale(2, RoundingMode.UNNECESSARY);
        boolean hasUnavailableItems = false;
        for (CartLine line : lines) {
            BigDecimal lineTotal = lineTotal(line.unitPrice(), line.quantity());
            items.add(new CheckoutItemView(
                    line.cartItemId(),
                    line.itemId(),
                    line.itemName(),
                    line.unitPrice(),
                    line.quantity(),
                    lineTotal,
                    line.available()));
            totalQuantity += line.quantity();
            totalAmount = totalAmount.add(lineTotal);
            hasUnavailableItems = hasUnavailableItems || !line.available();
        }

        List<AddressOptionView> addresses = orderRepository.listAddresses(customerId).stream()
                .map(address -> new AddressOptionView(
                        address.addressId(),
                        address.label(),
                        address.recipientName(),
                        address.recipientPhone(),
                        address.city(),
                        address.addressLine(),
                        address.isDefault()))
                .toList();
        Long defaultAddressId = addresses.stream()
                .filter(AddressOptionView::isDefault)
                .map(AddressOptionView::addressId)
                .findFirst()
                .orElse(addresses.isEmpty() ? null : addresses.getFirst().addressId());

        return new CheckoutPreviewView(
                store.storeId(),
                store.name(),
                store.open(),
                store.city(),
                store.address(),
                store.openingHours(),
                items,
                totalQuantity,
                totalAmount,
                hasUnavailableItems,
                addresses,
                defaultAddressId);
    }

    private static BigDecimal lineTotal(BigDecimal unitPrice, int quantity) {
        return unitPrice.multiply(BigDecimal.valueOf(quantity)).setScale(2, RoundingMode.HALF_UP);
    }

    private static String normalizeRemark(String remark) {
        if (remark == null || remark.isBlank()) {
            return null;
        }
        String trimmed = remark.trim();
        if (trimmed.length() > MAX_REMARK_LENGTH) {
            throw OrderException.badRequest("remark must be at most 255 characters.");
        }
        return trimmed;
    }

    private static OrderStatus parseStatusFilter(String statusText) {
        if (statusText == null || statusText.isBlank()) {
            return null;
        }
        try {
            return OrderStatus.valueOf(statusText.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw OrderException.badRequest("Invalid order status filter.");
        }
    }

    private static void requirePositiveId(long value, String parameterName) {
        if (value <= 0) {
            throw OrderException.badRequest("Invalid " + parameterName + ".");
        }
    }
}
