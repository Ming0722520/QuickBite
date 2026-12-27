/*
 * 测试数据：
 * - 顾客 7 在门店 1（Jade Garden，营业中）购物车含 2 份 "Kung Pao Chicken"（32.00）与 1 份 "Fresh Soy Milk"（8.50），合计 72.50。
 * - 顾客 7 的默认收货地址为 address_id=5："88 West Nanjing Road, Apt 602", Shanghai。
 * - 订单 501 为新建订单；订单 502 属于其他顾客 user_id=99。
 *
 * 期望结果：
 * - 锁单按固定顺序执行：加锁读取购物车 → 写 orders[PENDING_PAYMENT] → 写 order_item 快照 → 清空本店购物车。
 * - 空购物车、含下架菜品、门店打烊、清空行数不一致均返回 409 且不写订单。
 * - 地址不属于当前顾客返回 404；备注空白归一化为 null，超过 255 字符返回 400。
 * - 订单历史按状态筛选解析，非法状态返回 400；查询他人订单返回 403。
 * - 结算确认页汇总金额、标记下架菜品并给出建议默认地址。
 *
 * 测试过程：
 * 1. 使用 Mockito 模拟 OrderRepository 与 CartSettlementPort 并注入 OrderService。
 * 2. 构造成功与失败场景，断言返回快照、异常状态码与写方法调用次数。
 * 3. 通过 InOrder 校验锁单事务内的调用顺序。
 */
package com.quickbite.modules.order.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.quickbite.modules.cart.CartLine;
import com.quickbite.modules.cart.CartSettlementPort;
import com.quickbite.modules.order.OrderDetail;
import com.quickbite.modules.order.OrderLine;
import com.quickbite.modules.order.OrderStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

/**
 * 验证订单锁单事务编排、订单历史筛选与结算确认页预览。
 */
@ExtendWith(MockitoExtension.class)
class OrderServiceTest {

    private static final long CUSTOMER_ID = 7L;
    private static final long STORE_ID = 1L;
    private static final long ADDRESS_ID = 5L;
    private static final String DELIVERY_ADDRESS = "88 West Nanjing Road, Apt 602, Shanghai";

    @Mock
    private OrderRepository orderRepository;

    @Mock
    private CartSettlementPort cartSettlementPort;

    @InjectMocks
    private OrderService orderService;

    /** 锁单必须按顺序写订单、写明细快照并清空本店购物车。 */
    @Test
    void createOrderLocksOrderSnapshotsItemsAndClearsCart() {
        List<CartLine> lines = sampleLines();
        stubOpenStore();
        when(cartSettlementPort.loadStoreCartForUpdate(CUSTOMER_ID, STORE_ID)).thenReturn(lines);
        when(orderRepository.findAddress(CUSTOMER_ID, ADDRESS_ID)).thenReturn(Optional.of(homeAddress()));
        when(orderRepository.insertOrder(
                        CUSTOMER_ID,
                        STORE_ID,
                        ADDRESS_ID,
                        "Taylor Xu",
                        "13800001006",
                        DELIVERY_ADDRESS,
                        "No peanuts",
                        new BigDecimal("72.50")))
                .thenReturn(501L);
        when(cartSettlementPort.removeStoreCartItems(CUSTOMER_ID, STORE_ID)).thenReturn(2);
        when(orderRepository.findDetail(501L)).thenReturn(Optional.of(detail(501L, OrderStatus.PENDING_PAYMENT)));

        OrderDetail result =
                orderService.createOrder(CUSTOMER_ID, new CreateOrderRequest(STORE_ID, ADDRESS_ID, "  No peanuts  "));

        InOrder inOrder = inOrder(cartSettlementPort, orderRepository);
        inOrder.verify(cartSettlementPort).loadStoreCartForUpdate(CUSTOMER_ID, STORE_ID);
        inOrder.verify(orderRepository)
                .insertOrder(
                        CUSTOMER_ID,
                        STORE_ID,
                        ADDRESS_ID,
                        "Taylor Xu",
                        "13800001006",
                        DELIVERY_ADDRESS,
                        "No peanuts",
                        new BigDecimal("72.50"));
        inOrder.verify(orderRepository).insertOrderItems(501L, lines);
        inOrder.verify(cartSettlementPort).removeStoreCartItems(CUSTOMER_ID, STORE_ID);
        assertEquals(501L, result.orderId());
        assertEquals(OrderStatus.PENDING_PAYMENT, result.status());
    }

    /** 空白备注必须归一化为 null 后落库。 */
    @Test
    void createOrderNormalizesBlankRemarkToNull() {
        List<CartLine> lines = sampleLines();
        stubOpenStore();
        when(cartSettlementPort.loadStoreCartForUpdate(CUSTOMER_ID, STORE_ID)).thenReturn(lines);
        when(orderRepository.findAddress(CUSTOMER_ID, ADDRESS_ID)).thenReturn(Optional.of(homeAddress()));
        when(orderRepository.insertOrder(
                        CUSTOMER_ID,
                        STORE_ID,
                        ADDRESS_ID,
                        "Taylor Xu",
                        "13800001006",
                        DELIVERY_ADDRESS,
                        null,
                        new BigDecimal("72.50")))
                .thenReturn(501L);
        when(cartSettlementPort.removeStoreCartItems(CUSTOMER_ID, STORE_ID)).thenReturn(2);
        when(orderRepository.findDetail(501L)).thenReturn(Optional.of(detail(501L, OrderStatus.PENDING_PAYMENT)));

        orderService.createOrder(CUSTOMER_ID, new CreateOrderRequest(STORE_ID, ADDRESS_ID, "   "));

        verify(orderRepository)
                .insertOrder(
                        CUSTOMER_ID,
                        STORE_ID,
                        ADDRESS_ID,
                        "Taylor Xu",
                        "13800001006",
                        DELIVERY_ADDRESS,
                        null,
                        new BigDecimal("72.50"));
    }

    /** 超过 255 字符的备注必须在触达仓储前返回 400。 */
    @Test
    void createOrderRejectsOverlongRemark() {
        String overlong = "x".repeat(256);

        OrderException exception = assertThrows(
                OrderException.class,
                () -> orderService.createOrder(CUSTOMER_ID, new CreateOrderRequest(STORE_ID, ADDRESS_ID, overlong)));

        assertEquals(HttpStatus.BAD_REQUEST, exception.status());
        assertEquals(40000, exception.code());
        verifyNoInteractions(orderRepository, cartSettlementPort);
    }

    /** 缺失门店或地址参数必须返回 400。 */
    @Test
    void createOrderValidatesRequiredIds() {
        assertBadRequest(() -> orderService.createOrder(CUSTOMER_ID, null));
        assertBadRequest(() -> orderService.createOrder(CUSTOMER_ID, new CreateOrderRequest(null, ADDRESS_ID, null)));
        assertBadRequest(() -> orderService.createOrder(CUSTOMER_ID, new CreateOrderRequest(STORE_ID, null, null)));
        assertBadRequest(() -> orderService.createOrder(CUSTOMER_ID, new CreateOrderRequest(0L, ADDRESS_ID, null)));

        verifyNoInteractions(orderRepository, cartSettlementPort);
    }

    /** 空购物车锁单必须冲突且不写入订单。 */
    @Test
    void createOrderRejectsEmptyStoreCart() {
        stubOpenStore();
        when(cartSettlementPort.loadStoreCartForUpdate(CUSTOMER_ID, STORE_ID)).thenReturn(List.of());

        OrderException exception = assertThrows(
                OrderException.class,
                () -> orderService.createOrder(CUSTOMER_ID, new CreateOrderRequest(STORE_ID, ADDRESS_ID, null)));

        assertEquals(HttpStatus.CONFLICT, exception.status());
        assertEquals("Cart is empty for this store.", exception.getMessage());
        verify(orderRepository, never())
                .insertOrder(anyLong(), anyLong(), anyLong(), any(), any(), any(), any(), any());
    }

    /** 购物车含已下架菜品时必须整体拒绝锁单。 */
    @Test
    void createOrderRejectsUnavailableItems() {
        stubOpenStore();
        List<CartLine> lines = List.of(
                new CartLine(11L, 1L, "Kung Pao Chicken", new BigDecimal("32.00"), 2, true),
                new CartLine(13L, 9L, "Seasonal Soup", new BigDecimal("12.00"), 1, false));
        when(cartSettlementPort.loadStoreCartForUpdate(CUSTOMER_ID, STORE_ID)).thenReturn(lines);

        OrderException exception = assertThrows(
                OrderException.class,
                () -> orderService.createOrder(CUSTOMER_ID, new CreateOrderRequest(STORE_ID, ADDRESS_ID, null)));

        assertEquals(HttpStatus.CONFLICT, exception.status());
        assertEquals("Some items are no longer available.", exception.getMessage());
        verify(orderRepository, never())
                .insertOrder(anyLong(), anyLong(), anyLong(), any(), any(), any(), any(), any());
        verify(cartSettlementPort, never()).removeStoreCartItems(CUSTOMER_ID, STORE_ID);
    }

    /** 打烊门店不得锁单，且不读取购物车。 */
    @Test
    void createOrderRejectsClosedStore() {
        when(orderRepository.findStore(STORE_ID))
                .thenReturn(Optional.of(new OrderRepository.StoreCheckoutInfo(
                        STORE_ID, "Jade Garden", "Shanghai", "12 Tianhe Road", "020-88880001", "10:00-22:00", false)));

        OrderException exception = assertThrows(
                OrderException.class,
                () -> orderService.createOrder(CUSTOMER_ID, new CreateOrderRequest(STORE_ID, ADDRESS_ID, null)));

        assertEquals(HttpStatus.CONFLICT, exception.status());
        assertEquals("Store is currently closed.", exception.getMessage());
        verifyNoInteractions(cartSettlementPort);
        verify(orderRepository, never())
                .insertOrder(anyLong(), anyLong(), anyLong(), any(), any(), any(), any(), any());
    }

    /** 地址不存在或不属于当前顾客必须返回 404 并回滚已写订单。 */
    @Test
    void createOrderRejectsForeignAddress() {
        stubOpenStore();
        when(cartSettlementPort.loadStoreCartForUpdate(CUSTOMER_ID, STORE_ID)).thenReturn(sampleLines());
        when(orderRepository.findAddress(CUSTOMER_ID, ADDRESS_ID)).thenReturn(Optional.empty());

        OrderException exception = assertThrows(
                OrderException.class,
                () -> orderService.createOrder(CUSTOMER_ID, new CreateOrderRequest(STORE_ID, ADDRESS_ID, null)));

        assertEquals(HttpStatus.NOT_FOUND, exception.status());
        assertEquals("Address not found.", exception.getMessage());
        verify(orderRepository, never())
                .insertOrder(anyLong(), anyLong(), anyLong(), any(), any(), any(), any(), any());
    }

    /** 清空购物车行数与加锁读取行数不一致时必须冲突以触发回滚。 */
    @Test
    void createOrderRejectsConcurrentCartMutation() {
        stubOpenStore();
        when(cartSettlementPort.loadStoreCartForUpdate(CUSTOMER_ID, STORE_ID)).thenReturn(sampleLines());
        when(orderRepository.findAddress(CUSTOMER_ID, ADDRESS_ID)).thenReturn(Optional.of(homeAddress()));
        when(orderRepository.insertOrder(
                        CUSTOMER_ID,
                        STORE_ID,
                        ADDRESS_ID,
                        "Taylor Xu",
                        "13800001006",
                        DELIVERY_ADDRESS,
                        null,
                        new BigDecimal("72.50")))
                .thenReturn(501L);
        when(cartSettlementPort.removeStoreCartItems(CUSTOMER_ID, STORE_ID)).thenReturn(1);

        OrderException exception = assertThrows(
                OrderException.class,
                () -> orderService.createOrder(CUSTOMER_ID, new CreateOrderRequest(STORE_ID, ADDRESS_ID, null)));

        assertEquals(HttpStatus.CONFLICT, exception.status());
        assertEquals("Cart changed during checkout. Please review your cart and try again.", exception.getMessage());
        verify(orderRepository, never()).findDetail(501L);
    }

    /** 订单历史必须把合法状态解析为枚举并交给仓储筛选。 */
    @Test
    void listOrdersParsesStatusFilter() {
        when(orderRepository.listByUser(CUSTOMER_ID, OrderStatus.PAID))
                .thenReturn(List.of(detail(502L, OrderStatus.PAID)));

        List<OrderDetail> orders = orderService.listOrders(CUSTOMER_ID, " paid ");

        assertEquals(1, orders.size());
        assertEquals(OrderStatus.PAID, orders.getFirst().status());
        verify(orderRepository).listByUser(CUSTOMER_ID, OrderStatus.PAID);
    }

    /** 缺省或空白状态筛选必须返回全部状态订单。 */
    @Test
    void listOrdersTreatsBlankStatusAsAll() {
        when(orderRepository.listByUser(CUSTOMER_ID, null)).thenReturn(List.of());

        assertTrue(orderService.listOrders(CUSTOMER_ID, "  ").isEmpty());

        verify(orderRepository).listByUser(CUSTOMER_ID, null);
    }

    /** 非法状态筛选必须返回 400。 */
    @Test
    void listOrdersRejectsUnknownStatusFilter() {
        OrderException exception =
                assertThrows(OrderException.class, () -> orderService.listOrders(CUSTOMER_ID, "EATING"));

        assertEquals(HttpStatus.BAD_REQUEST, exception.status());
        assertEquals("Invalid order status filter.", exception.getMessage());
        verifyNoInteractions(orderRepository);
    }

    /** 查询他人订单必须返回 403，查询不存在订单返回 404。 */
    @Test
    void getOrderEnforcesOwnership() {
        when(orderRepository.findOwnership(502L))
                .thenReturn(Optional.of(new OrderRepository.OrderOwnership(99L, 2L, OrderStatus.PAID)));
        when(orderRepository.findOwnership(404L)).thenReturn(Optional.empty());

        OrderException forbidden = assertThrows(OrderException.class, () -> orderService.getOrder(CUSTOMER_ID, 502L));
        OrderException missing = assertThrows(OrderException.class, () -> orderService.getOrder(CUSTOMER_ID, 404L));

        assertEquals(HttpStatus.FORBIDDEN, forbidden.status());
        assertEquals(40300, forbidden.code());
        assertEquals(HttpStatus.NOT_FOUND, missing.status());
        verify(orderRepository, never()).findDetail(anyLong());
    }

    /** 结算确认页必须汇总本店购物车金额、标记下架菜品并默认选中默认地址。 */
    @Test
    void getCheckoutPreviewBuildsTotalsAndDefaultAddress() {
        stubOpenStore();
        when(cartSettlementPort.loadStoreCart(CUSTOMER_ID, STORE_ID))
                .thenReturn(List.of(
                        new CartLine(11L, 1L, "Kung Pao Chicken", new BigDecimal("32.00"), 2, true),
                        new CartLine(13L, 9L, "Seasonal Soup", new BigDecimal("12.00"), 1, false)));
        when(orderRepository.listAddresses(CUSTOMER_ID))
                .thenReturn(List.of(
                        new OrderRepository.AddressSnapshot(
                                4L, "Office", "Taylor Xu", "13800001006", "Shanghai", "1 Century Avenue", false),
                        homeAddress()));

        CheckoutPreviewView preview = orderService.getCheckoutPreview(CUSTOMER_ID, STORE_ID);

        assertEquals("Jade Garden", preview.storeName());
        assertTrue(preview.storeOpen());
        assertEquals(2, preview.items().size());
        assertEquals(3, preview.totalQuantity());
        assertEquals(new BigDecimal("76.00"), preview.totalAmount());
        assertTrue(preview.hasUnavailableItems());
        assertEquals(2, preview.addresses().size());
        assertEquals(5L, preview.defaultAddressId());
        assertEquals(new BigDecimal("64.00"), preview.items().getFirst().lineTotal());
        assertTrue(preview.items().getFirst().available());
        assertFalse(preview.items().get(1).available());
    }

    /** 地址簿为空时确认页必须返回 null 默认地址。 */
    @Test
    void getCheckoutPreviewReturnsNullDefaultAddressWhenAddressBookIsEmpty() {
        stubOpenStore();
        when(cartSettlementPort.loadStoreCart(CUSTOMER_ID, STORE_ID)).thenReturn(List.of());
        when(orderRepository.listAddresses(CUSTOMER_ID)).thenReturn(List.of());

        CheckoutPreviewView preview = orderService.getCheckoutPreview(CUSTOMER_ID, STORE_ID);

        assertNull(preview.defaultAddressId());
        assertTrue(preview.items().isEmpty());
        assertEquals(new BigDecimal("0.00"), preview.totalAmount());
        assertEquals(0, preview.totalQuantity());
        assertFalse(preview.hasUnavailableItems());
    }

    /** 结算确认页查询不存在门店必须返回 404。 */
    @Test
    void getCheckoutPreviewRejectsMissingStore() {
        when(orderRepository.findStore(99L)).thenReturn(Optional.empty());

        OrderException exception =
                assertThrows(OrderException.class, () -> orderService.getCheckoutPreview(CUSTOMER_ID, 99L));

        assertEquals(HttpStatus.NOT_FOUND, exception.status());
        verify(cartSettlementPort, never()).loadStoreCart(CUSTOMER_ID, 99L);
    }

    private void stubOpenStore() {
        when(orderRepository.findStore(STORE_ID))
                .thenReturn(Optional.of(new OrderRepository.StoreCheckoutInfo(
                        STORE_ID,
                        "Jade Garden",
                        "Shanghai",
                        "12 Tianhe Road, Tianhe District",
                        "020-88880001",
                        "10:00-22:00",
                        true)));
    }

    private static List<CartLine> sampleLines() {
        return List.of(
                new CartLine(11L, 1L, "Kung Pao Chicken", new BigDecimal("32.00"), 2, true),
                new CartLine(12L, 3L, "Fresh Soy Milk", new BigDecimal("8.50"), 1, true));
    }

    private static OrderRepository.AddressSnapshot homeAddress() {
        return new OrderRepository.AddressSnapshot(
                ADDRESS_ID, "Home", "Taylor Xu", "13800001006", "Shanghai", "88 West Nanjing Road, Apt 602", true);
    }

    private static OrderDetail detail(long orderId, OrderStatus status) {
        Instant createdAt = Instant.parse("2026-12-20T04:00:00Z");
        return new OrderDetail(
                orderId,
                STORE_ID,
                "Jade Garden",
                status,
                "Taylor Xu",
                "13800001006",
                DELIVERY_ADDRESS,
                "No peanuts",
                new BigDecimal("72.50"),
                status == OrderStatus.PENDING_PAYMENT ? null : "CARD",
                status == OrderStatus.PENDING_PAYMENT ? null : createdAt.plusSeconds(60),
                createdAt,
                createdAt.plusSeconds(60),
                List.of(new OrderLine(1L, "Kung Pao Chicken", new BigDecimal("32.00"), 2, new BigDecimal("64.00"))));
    }

    private static void assertBadRequest(org.junit.jupiter.api.function.Executable executable) {
        OrderException exception = assertThrows(OrderException.class, executable);
        assertEquals(HttpStatus.BAD_REQUEST, exception.status());
        assertEquals(40000, exception.code());
    }
}
