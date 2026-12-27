/*
 * 测试数据：
 * - 顾客 7 在门店 1（Jade Garden，营业中）加购菜品 1 "Kung Pao Chicken"，单价 32.00。
 * - 购物车行 11 归属门店 1；购物车行 55 不存在或不属于当前顾客。
 * - 菜品 1 可售，菜品 9 已下架，菜品 404 不存在。
 *
 * 期望结果：
 * - 新加购插入 cart_item；已存在时在行锁保护下累加数量，超过 99 返回 409。
 * - 下架菜品加购返回 409，不存在菜品返回 404，非法数量返回 400 且不触达仓储。
 * - 修改/删除他人购物车行返回 404；改量、删行、清空均返回所属门店最新购物车快照。
 * - 购物车小计等于各行单价乘以数量之和，并正确标记是否存在下架菜品。
 *
 * 测试过程：
 * 1. 使用 Mockito 模拟 CartRepository 并注入 CartService。
 * 2. 分别构造加购、改量、删行、清空场景并断言返回值或异常状态码。
 * 3. 核对仓储写方法是否被调用以及调用参数。
 */
package com.quickbite.modules.cart.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.OptionalLong;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

/**
 * 验证按门店隔离的购物车业务规则与数量上限。
 */
@ExtendWith(MockitoExtension.class)
class CartServiceTest {

    private static final long CUSTOMER_ID = 7L;
    private static final long STORE_ID = 1L;

    @Mock
    private CartRepository cartRepository;

    @InjectMocks
    private CartService cartService;

    /** 首次加购必须插入购物车行并返回门店购物车快照。 */
    @Test
    void addItemInsertsNewCartLine() {
        when(cartRepository.findItem(1L)).thenReturn(Optional.of(new CartRepository.ItemTarget(1L, STORE_ID, true)));
        when(cartRepository.findQuantityForUpdate(CUSTOMER_ID, 1L)).thenReturn(OptionalInt.empty());
        when(cartRepository.insert(CUSTOMER_ID, 1L, 2)).thenReturn(1);
        stubStoreView(List.of(row(11L, 1L, "Kung Pao Chicken", "32.00", 2, true)));

        CartView view = cartService.addItem(CUSTOMER_ID, new CartItemAddRequest(1L, 2));

        verify(cartRepository).insert(CUSTOMER_ID, 1L, 2);
        verify(cartRepository, never()).updateQuantity(CUSTOMER_ID, 1L, 2);
        assertEquals(STORE_ID, view.storeId());
        assertEquals("Jade Garden", view.storeName());
        assertTrue(view.storeOpen());
        assertEquals(1, view.items().size());
        assertEquals(2, view.totalQuantity());
        assertEquals(new BigDecimal("64.00"), view.subtotal());
        assertFalse(view.hasUnavailableItems());
        assertEquals(new BigDecimal("64.00"), view.items().getFirst().lineTotal());
    }

    /** 已存在的购物车行必须在行锁保护下累加数量。 */
    @Test
    void addItemMergesExistingQuantity() {
        when(cartRepository.findItem(1L)).thenReturn(Optional.of(new CartRepository.ItemTarget(1L, STORE_ID, true)));
        when(cartRepository.findQuantityForUpdate(CUSTOMER_ID, 1L)).thenReturn(OptionalInt.of(2));
        when(cartRepository.updateQuantity(CUSTOMER_ID, 1L, 5)).thenReturn(1);
        stubStoreView(List.of(row(11L, 1L, "Kung Pao Chicken", "32.00", 5, true)));

        CartView view = cartService.addItem(CUSTOMER_ID, new CartItemAddRequest(1L, 3));

        verify(cartRepository).updateQuantity(CUSTOMER_ID, 1L, 5);
        verify(cartRepository, never()).insert(CUSTOMER_ID, 1L, 3);
        assertEquals(5, view.totalQuantity());
        assertEquals(new BigDecimal("160.00"), view.subtotal());
    }

    /** 累加后超过 99 件必须冲突回滚，不写入新数量。 */
    @Test
    void addItemRejectsQuantityOverLimit() {
        when(cartRepository.findItem(1L)).thenReturn(Optional.of(new CartRepository.ItemTarget(1L, STORE_ID, true)));
        when(cartRepository.findQuantityForUpdate(CUSTOMER_ID, 1L)).thenReturn(OptionalInt.of(98));

        CartException exception = assertThrows(
                CartException.class, () -> cartService.addItem(CUSTOMER_ID, new CartItemAddRequest(1L, 2)));

        assertEquals(HttpStatus.CONFLICT, exception.status());
        assertEquals(40900, exception.code());
        verify(cartRepository, never()).updateQuantity(CUSTOMER_ID, 1L, 100);
        verify(cartRepository, never()).insert(CUSTOMER_ID, 1L, 2);
    }

    /** 已下架菜品不得加入购物车。 */
    @Test
    void addItemRejectsUnavailableDish() {
        when(cartRepository.findItem(9L)).thenReturn(Optional.of(new CartRepository.ItemTarget(9L, STORE_ID, false)));

        CartException exception = assertThrows(
                CartException.class, () -> cartService.addItem(CUSTOMER_ID, new CartItemAddRequest(9L, 1)));

        assertEquals(HttpStatus.CONFLICT, exception.status());
        assertEquals(40900, exception.code());
        verify(cartRepository, never()).findQuantityForUpdate(CUSTOMER_ID, 9L);
    }

    /** 不存在的菜品必须返回 404。 */
    @Test
    void addItemRejectsMissingDish() {
        when(cartRepository.findItem(404L)).thenReturn(Optional.empty());

        CartException exception = assertThrows(
                CartException.class, () -> cartService.addItem(CUSTOMER_ID, new CartItemAddRequest(404L, 1)));

        assertEquals(HttpStatus.NOT_FOUND, exception.status());
        assertEquals(40400, exception.code());
    }

    /** 数量越界或缺失必须在触达仓储前返回 400。 */
    @Test
    void addItemValidatesQuantityBounds() {
        assertBadRequest(() -> cartService.addItem(CUSTOMER_ID, new CartItemAddRequest(1L, 0)));
        assertBadRequest(() -> cartService.addItem(CUSTOMER_ID, new CartItemAddRequest(1L, 100)));
        assertBadRequest(() -> cartService.addItem(CUSTOMER_ID, new CartItemAddRequest(1L, null)));
        assertBadRequest(() -> cartService.addItem(CUSTOMER_ID, new CartItemAddRequest(null, 1)));
        assertBadRequest(() -> cartService.addItem(CUSTOMER_ID, null));

        verifyNoInteractions(cartRepository);
    }

    /** 修改数量必须只作用于当前顾客自己的购物车行。 */
    @Test
    void updateItemChangesOwnedCartLine() {
        when(cartRepository.findStoreIdForOwnedItem(11L, CUSTOMER_ID)).thenReturn(OptionalLong.of(STORE_ID));
        when(cartRepository.updateQuantityById(11L, CUSTOMER_ID, 4)).thenReturn(1);
        stubStoreView(List.of(row(11L, 1L, "Kung Pao Chicken", "32.00", 4, true)));

        CartView view = cartService.updateItem(CUSTOMER_ID, 11L, new CartItemUpdateRequest(4));

        verify(cartRepository).updateQuantityById(11L, CUSTOMER_ID, 4);
        assertEquals(4, view.items().getFirst().quantity());
        assertEquals(new BigDecimal("128.00"), view.subtotal());
    }

    /** 修改不存在或不属于当前顾客的购物车行必须返回 404。 */
    @Test
    void updateItemRejectsForeignCartLine() {
        when(cartRepository.findStoreIdForOwnedItem(55L, CUSTOMER_ID)).thenReturn(OptionalLong.empty());

        CartException exception = assertThrows(
                CartException.class, () -> cartService.updateItem(CUSTOMER_ID, 55L, new CartItemUpdateRequest(2)));

        assertEquals(HttpStatus.NOT_FOUND, exception.status());
        verify(cartRepository, never()).updateQuantityById(55L, CUSTOMER_ID, 2);
    }

    /** 修改数量越界必须在触达仓储前返回 400。 */
    @Test
    void updateItemValidatesQuantityBounds() {
        assertBadRequest(() -> cartService.updateItem(CUSTOMER_ID, 11L, new CartItemUpdateRequest(0)));
        assertBadRequest(() -> cartService.updateItem(CUSTOMER_ID, 11L, new CartItemUpdateRequest(100)));
        assertBadRequest(() -> cartService.updateItem(CUSTOMER_ID, 11L, null));

        verifyNoInteractions(cartRepository);
    }

    /** 删除自己的购物车行后返回该门店最新购物车。 */
    @Test
    void removeItemDeletesOwnedCartLine() {
        when(cartRepository.findStoreIdForOwnedItem(11L, CUSTOMER_ID)).thenReturn(OptionalLong.of(STORE_ID));
        when(cartRepository.deleteOwnedItem(11L, CUSTOMER_ID)).thenReturn(1);
        stubStoreView(List.of());

        CartView view = cartService.removeItem(CUSTOMER_ID, 11L);

        verify(cartRepository).deleteOwnedItem(11L, CUSTOMER_ID);
        assertTrue(view.items().isEmpty());
        assertEquals(0, view.totalQuantity());
        assertEquals(new BigDecimal("0.00"), view.subtotal());
    }

    /** 删除他人购物车行必须返回 404 且不执行删除。 */
    @Test
    void removeItemRejectsForeignCartLine() {
        when(cartRepository.findStoreIdForOwnedItem(55L, CUSTOMER_ID)).thenReturn(OptionalLong.empty());

        CartException exception = assertThrows(CartException.class, () -> cartService.removeItem(CUSTOMER_ID, 55L));

        assertEquals(HttpStatus.NOT_FOUND, exception.status());
        verify(cartRepository, never()).deleteOwnedItem(55L, CUSTOMER_ID);
    }

    /** 清空门店购物车只删除该门店关联行，并返回空快照。 */
    @Test
    void clearCartRemovesStoreScopedItems() {
        when(cartRepository.removeStoreCartItems(CUSTOMER_ID, STORE_ID)).thenReturn(2);
        stubStoreView(List.of());

        CartView view = cartService.clearCart(CUSTOMER_ID, STORE_ID);

        verify(cartRepository).removeStoreCartItems(CUSTOMER_ID, STORE_ID);
        assertTrue(view.items().isEmpty());
        assertEquals(new BigDecimal("0.00"), view.subtotal());
    }

    /** 查询不存在的门店必须返回 404。 */
    @Test
    void getCartRejectsMissingStore() {
        when(cartRepository.findStore(99L)).thenReturn(Optional.empty());

        CartException exception = assertThrows(CartException.class, () -> cartService.getCart(CUSTOMER_ID, 99L));

        assertEquals(HttpStatus.NOT_FOUND, exception.status());
        assertEquals("Store not found.", exception.getMessage());
    }

    /** 购物车包含下架菜品时必须标记并汇总全部行小计。 */
    @Test
    void cartViewFlagsUnavailableItems() {
        when(cartRepository.findStore(STORE_ID))
                .thenReturn(Optional.of(new CartRepository.StoreRef(STORE_ID, "Jade Garden", true)));
        when(cartRepository.findStoreCartRows(CUSTOMER_ID, STORE_ID, false))
                .thenReturn(List.of(
                        row(11L, 1L, "Kung Pao Chicken", "32.00", 1, true),
                        row(12L, 9L, "Seasonal Soup", "8.50", 3, false)));

        CartView view = cartService.getCart(CUSTOMER_ID, STORE_ID);

        assertTrue(view.hasUnavailableItems());
        assertEquals(4, view.totalQuantity());
        assertEquals(new BigDecimal("57.50"), view.subtotal());
        assertEquals(new BigDecimal("25.50"), view.items().get(1).lineTotal());
    }

    private void stubStoreView(List<CartRepository.CartItemRow> rows) {
        when(cartRepository.findStore(STORE_ID))
                .thenReturn(Optional.of(new CartRepository.StoreRef(STORE_ID, "Jade Garden", true)));
        when(cartRepository.findStoreCartRows(CUSTOMER_ID, STORE_ID, false)).thenReturn(rows);
    }

    private static CartRepository.CartItemRow row(
            long cartItemId, long itemId, String name, String price, int quantity, boolean available) {
        return new CartRepository.CartItemRow(
                cartItemId,
                itemId,
                name,
                "Description",
                "https://cdn.quickbite.test/item.jpg",
                new BigDecimal(price),
                quantity,
                available);
    }

    private static void assertBadRequest(org.junit.jupiter.api.function.Executable executable) {
        CartException exception = assertThrows(CartException.class, executable);
        assertEquals(HttpStatus.BAD_REQUEST, exception.status());
        assertEquals(40000, exception.code());
    }
}
