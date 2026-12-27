/*
 * 测试数据：
 * - V4 种子：顾客 7（Morgan Li）收货地址 5 为默认地址 "200 Wujiaochang Road", Shanghai。
 * - 门店 1 "QuickBite Central Kitchen" 营业中；菜品 1 "Herb Chicken Rice" 32.00、菜品 3 "Jasmine Iced Tea" 12.00 均在其可售菜单中。
 * - 门店 2 "QuickBite Riverside" 的菜品 6 "Spicy Beef Noodles" 36.00 用于验证跨店购物车隔离。
 * - 种子订单 1013 为顾客 7 的 PENDING_PAYMENT 订单；种子订单 1012 属于顾客 6。
 * - 全部写操作在回滚事务中执行，不污染种子数据库；仅在 QUICKBITE_IT=true 时运行。
 *
 * 期望结果：
 * - 同一顾客可在多家门店分别持有购物车，单店快照与金额汇总互不串店。
 * - 锁单后订单状态为 PENDING_PAYMENT，总额 76.00，收货信息与菜名/单价形成快照，门店 1 购物车被清空而门店 2 购物车保留。
 * - 菜单改价后历史订单仍返回成交时快照 32.00；付款后状态 PAID 并写入 CARD 与 paid_at，重复付款或已付款取消返回 409。
 * - 取消未付订单 1013 后状态 CANCELLED，随后付款返回 409；访问他人订单返回 403。
 * - 门店搜索按菜品关键词命中门店 1 并返回命中菜品；门店 1 菜单按分类返回 Rice Bowls 下的 3 个菜品。
 *
 * 测试过程：
 * 1. 启动 Spring Boot 完整上下文并由 Flyway 在 MySQL 8.4 执行 V1-V4。
 * 2. 通过 CartService、OrderService、CustomerOrderService、OrderStateService、StorefrontService 执行业务流程。
 * 3. 断言快照字段、金额、状态码、事件结果与购物车清空范围。
 */
package com.quickbite.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.quickbite.modules.cart.internal.CartException;
import com.quickbite.modules.cart.internal.CartItemAddRequest;
import com.quickbite.modules.cart.internal.CartItemUpdateRequest;
import com.quickbite.modules.cart.internal.CartService;
import com.quickbite.modules.cart.internal.CartView;
import com.quickbite.modules.order.OrderDetail;
import com.quickbite.modules.order.OrderStateService;
import com.quickbite.modules.order.OrderStatus;
import com.quickbite.modules.order.internal.AddressOptionView;
import com.quickbite.modules.order.internal.CheckoutPreviewView;
import com.quickbite.modules.order.internal.CreateOrderRequest;
import com.quickbite.modules.order.internal.CustomerOrderService;
import com.quickbite.modules.order.internal.CustomerOrderSummaryView;
import com.quickbite.modules.order.internal.MenuCategoryView;
import com.quickbite.modules.order.internal.OrderException;
import com.quickbite.modules.order.internal.OrderService;
import com.quickbite.modules.order.internal.StoreMenuView;
import com.quickbite.modules.order.internal.StoreSearchView;
import com.quickbite.modules.order.internal.StoreSummaryView;
import com.quickbite.modules.order.internal.StorefrontService;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;

/**
 * 验证成员二“点餐下单与收银”在真实 MySQL 上的购物车隔离、锁单快照、付款、取消与门店搜索。
 */
@SpringBootTest
@Transactional
@EnabledIfEnvironmentVariable(named = "QUICKBITE_IT", matches = "true")
class OrderingFlowIntegrationTest {

    private static final long CUSTOMER_ID = 7L;
    private static final long STORE_CENTRAL = 1L;
    private static final long STORE_RIVERSIDE = 2L;
    private static final long ADDRESS_ID = 5L;

    @Autowired
    private CartService cartService;

    @Autowired
    private OrderService orderService;

    @Autowired
    private CustomerOrderService customerOrderService;

    @Autowired
    private OrderStateService orderStateService;

    @Autowired
    private StorefrontService storefrontService;

    @Autowired
    private JdbcClient jdbcClient;

    /** 同一顾客的购物车必须按门店隔离，加购累加、改量、删行与清空均只影响对应门店。 */
    @Test
    void cartIsIsolatedPerStoreAndEnforcesQuantityRules() {
        CartView afterFirstAdd = cartService.addItem(CUSTOMER_ID, new CartItemAddRequest(1L, 2));
        assertEquals(STORE_CENTRAL, afterFirstAdd.storeId());
        assertEquals("QuickBite Central Kitchen", afterFirstAdd.storeName());
        assertEquals(1, afterFirstAdd.items().size());
        assertEquals(new BigDecimal("64.00"), afterFirstAdd.subtotal());

        CartView afterMerge = cartService.addItem(CUSTOMER_ID, new CartItemAddRequest(1L, 1));
        assertEquals(3, afterMerge.items().getFirst().quantity());
        assertEquals(new BigDecimal("96.00"), afterMerge.subtotal());

        cartService.addItem(CUSTOMER_ID, new CartItemAddRequest(3L, 2));
        CartView riverside = cartService.addItem(CUSTOMER_ID, new CartItemAddRequest(6L, 1));

        assertEquals(STORE_RIVERSIDE, riverside.storeId());
        assertEquals(1, riverside.items().size());
        assertEquals("Spicy Beef Noodles", riverside.items().getFirst().itemName());
        assertEquals(new BigDecimal("36.00"), riverside.subtotal());

        CartView central = cartService.getCart(CUSTOMER_ID, STORE_CENTRAL);
        assertEquals(2, central.items().size());
        assertEquals(5, central.totalQuantity());
        assertEquals(new BigDecimal("120.00"), central.subtotal());
        assertFalse(central.hasUnavailableItems());

        long teaCartItemId = central.items().get(1).cartItemId();
        CartView afterUpdate = cartService.updateItem(CUSTOMER_ID, teaCartItemId, new CartItemUpdateRequest(1));
        assertEquals(new BigDecimal("108.00"), afterUpdate.subtotal());

        CartView afterRemove = cartService.removeItem(CUSTOMER_ID, teaCartItemId);
        assertEquals(1, afterRemove.items().size());
        assertEquals(new BigDecimal("96.00"), afterRemove.subtotal());

        CartException overflow = assertThrows(
                CartException.class, () -> cartService.addItem(CUSTOMER_ID, new CartItemAddRequest(1L, 97)));
        assertEquals(HttpStatus.CONFLICT, overflow.status());

        CartView cleared = cartService.clearCart(CUSTOMER_ID, STORE_CENTRAL);
        assertTrue(cleared.items().isEmpty());
        assertEquals(new BigDecimal("0.00"), cleared.subtotal());
        assertEquals(
                1, cartService.getCart(CUSTOMER_ID, STORE_RIVERSIDE).items().size());
    }

    /** 锁单必须写入收货与菜品单价快照、清空本店购物车，付款后推进 PAID 且不可重复付款或取消。 */
    @Test
    void lockOrderSnapshotsPricesClearsCartAndPaySucceeds() {
        cartService.addItem(CUSTOMER_ID, new CartItemAddRequest(1L, 2));
        cartService.addItem(CUSTOMER_ID, new CartItemAddRequest(3L, 1));
        cartService.addItem(CUSTOMER_ID, new CartItemAddRequest(6L, 1));

        CheckoutPreviewView preview = orderService.getCheckoutPreview(CUSTOMER_ID, STORE_CENTRAL);
        assertEquals("QuickBite Central Kitchen", preview.storeName());
        assertEquals(2, preview.items().size());
        assertEquals(new BigDecimal("76.00"), preview.totalAmount());
        assertFalse(preview.hasUnavailableItems());
        assertEquals(1, preview.addresses().size());
        assertEquals(ADDRESS_ID, preview.defaultAddressId());
        AddressOptionView defaultAddress = preview.addresses().getFirst();
        assertTrue(defaultAddress.isDefault());
        assertEquals("Morgan Li", defaultAddress.recipientName());
        assertEquals("200 Wujiaochang Road", defaultAddress.addressLine());

        OrderDetail locked = orderService.createOrder(
                CUSTOMER_ID, new CreateOrderRequest(STORE_CENTRAL, ADDRESS_ID, "  Less oil  "));

        assertTrue(locked.orderId() > 1015L);
        assertEquals(OrderStatus.PENDING_PAYMENT, locked.status());
        assertEquals("Morgan Li", locked.contactName());
        assertEquals("13800001007", locked.contactPhone());
        assertEquals("200 Wujiaochang Road, Shanghai", locked.deliveryAddress());
        assertEquals("Less oil", locked.remark());
        assertEquals(new BigDecimal("76.00"), locked.totalAmount());
        assertNull(locked.paymentMethod());
        assertNull(locked.paidAt());
        assertNotNull(locked.createdAt());
        assertEquals(2, locked.items().size());
        assertEquals("Herb Chicken Rice", locked.items().getFirst().itemName());
        assertEquals(new BigDecimal("32.00"), locked.items().getFirst().unitPrice());
        assertEquals(2, locked.items().getFirst().quantity());
        assertEquals(new BigDecimal("64.00"), locked.items().getFirst().lineTotal());
        assertEquals("Jasmine Iced Tea", locked.items().get(1).itemName());

        assertTrue(cartService.getCart(CUSTOMER_ID, STORE_CENTRAL).items().isEmpty());
        assertEquals(
                1, cartService.getCart(CUSTOMER_ID, STORE_RIVERSIDE).items().size());

        jdbcClient.sql("UPDATE menu_item SET price = 99.99 WHERE item_id = 1").update();
        OrderDetail afterPriceChange = orderService.getOrder(CUSTOMER_ID, locked.orderId());
        assertEquals(
                new BigDecimal("32.00"), afterPriceChange.items().getFirst().unitPrice());

        OrderException emptyCart = assertThrows(
                OrderException.class,
                () -> orderService.createOrder(CUSTOMER_ID, new CreateOrderRequest(STORE_CENTRAL, ADDRESS_ID, null)));
        assertEquals(HttpStatus.CONFLICT, emptyCart.status());

        OrderDetail paid = orderStateService.payOrder(CUSTOMER_ID, locked.orderId(), " card ");

        assertEquals(OrderStatus.PAID, paid.status());
        assertEquals("CARD", paid.paymentMethod());
        assertNotNull(paid.paidAt());
        assertEquals(new BigDecimal("76.00"), paid.totalAmount());

        OrderException duplicatePay = assertThrows(
                OrderException.class, () -> orderStateService.payOrder(CUSTOMER_ID, locked.orderId(), "CARD"));
        assertEquals(HttpStatus.CONFLICT, duplicatePay.status());
        assertEquals("Order is not awaiting payment.", duplicatePay.getMessage());

        OrderException cancelPaid =
                assertThrows(OrderException.class, () -> orderStateService.cancelOrder(CUSTOMER_ID, locked.orderId()));
        assertEquals(HttpStatus.CONFLICT, cancelPaid.status());

        CustomerOrderSummaryView historyItem = customerOrderService.listOrders(CUSTOMER_ID).stream()
                .filter(order -> order.orderId() == locked.orderId())
                .findFirst()
                .orElseThrow();
        assertEquals(OrderStatus.PAID, historyItem.status());
        // CustomerOrderSummaryView.itemCount sums quantity: 2 x Herb Chicken Rice + 1 x Jasmine Iced Tea.
        assertEquals(3L, historyItem.itemCount());
        assertTrue(customerOrderService.listOrders(CUSTOMER_ID).stream()
                .anyMatch(order -> order.orderId() == locked.orderId() && order.status() == OrderStatus.PAID));
    }

    /** 取消未付订单后状态为 CANCELLED 且不可再付款；访问他人订单返回 403。 */
    @Test
    void cancelPendingOrderAndRejectCrossCustomerAccess() {
        OrderException foreign = assertThrows(OrderException.class, () -> orderService.getOrder(CUSTOMER_ID, 1012L));
        assertEquals(HttpStatus.FORBIDDEN, foreign.status());

        OrderDetail cancelled = orderStateService.cancelOrder(CUSTOMER_ID, 1013L);

        assertEquals(OrderStatus.CANCELLED, cancelled.status());
        assertNull(cancelled.paymentMethod());
        assertNull(cancelled.paidAt());

        OrderException payCancelled =
                assertThrows(OrderException.class, () -> orderStateService.payOrder(CUSTOMER_ID, 1013L, "WALLET"));
        assertEquals(HttpStatus.CONFLICT, payCancelled.status());
        assertEquals(
                HttpStatus.CONFLICT,
                assertThrows(OrderException.class, () -> orderStateService.cancelOrder(CUSTOMER_ID, 1013L))
                        .status());

        OrderException foreignCancel =
                assertThrows(OrderException.class, () -> orderStateService.cancelOrder(CUSTOMER_ID, 1012L));
        assertEquals(HttpStatus.FORBIDDEN, foreignCancel.status());
    }

    /** 点餐门面只读查询必须支持菜品关键词命中门店并返回两级分类菜单。 */
    @Test
    void storefrontSearchAndMenuExposeReadOnlyCatalog() {
        StoreSearchView search = storefrontService.searchStores("Shanghai", "herb chicken");

        assertTrue(search.cities().contains("Shanghai"));
        StoreSummaryView central = search.stores().stream()
                .filter(store -> store.storeId() == STORE_CENTRAL)
                .findFirst()
                .orElseThrow();
        assertEquals("QuickBite Central Kitchen", central.name());
        assertEquals("Herb Chicken Rice", central.matchedDishes().getFirst());
        assertTrue(central.availableDishCount() >= 5);

        StoreSearchView noMatch = storefrontService.searchStores("Shanghai", "sushi platter xyz");
        assertTrue(noMatch.stores().isEmpty());

        StoreMenuView menu = storefrontService.getStoreMenu(STORE_CENTRAL);
        assertEquals("QuickBite Central Kitchen", menu.store().name());
        assertTrue(menu.store().isOpen());
        assertEquals(3, menu.categories().size());
        MenuCategoryView mains = menu.categories().stream()
                .filter(category -> category.categoryId() == 1L)
                .findFirst()
                .orElseThrow();
        assertNull(mains.parentId());
        MenuCategoryView riceBowls = menu.categories().stream()
                .filter(category -> category.categoryId() == 7L)
                .findFirst()
                .orElseThrow();
        assertEquals(1L, riceBowls.parentId());
        assertEquals(3, riceBowls.items().size());
        assertEquals(
                List.of("Herb Chicken Rice", "Black Pepper Beef Rice", "Seasonal Mushroom Rice"),
                riceBowls.items().stream().map(item -> item.name()).toList());
    }
}
