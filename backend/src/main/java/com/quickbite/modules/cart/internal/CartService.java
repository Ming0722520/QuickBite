package com.quickbite.modules.cart.internal;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;
import java.util.OptionalLong;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 按门店隔离的购物车查询、加购、改量、删行与清空事务服务。
 */
@Service
public class CartService {

    private static final int MIN_QUANTITY = 1;
    private static final int MAX_QUANTITY = 99;

    private final CartRepository cartRepository;

    /**
     * @param cartRepository 购物车持久化仓储
     */
    public CartService(CartRepository cartRepository) {
        this.cartRepository = cartRepository;
    }

    /**
     * 查询当前顾客在指定门店的购物车快照。
     *
     * @param userId 顾客用户 ID
     * @param storeId 门店 ID
     * @return 单店购物车快照
     */
    @Transactional(readOnly = true)
    public CartView getCart(long userId, long storeId) {
        requirePositiveId(userId, "userId");
        requirePositiveId(storeId, "storeId");
        return buildView(userId, storeId);
    }

    /**
     * 加购指定菜品：不存在则插入购物车行，已存在则在行锁保护下累加数量。
     *
     * @param userId 顾客用户 ID
     * @param request 加购请求
     * @return 加购后所属门店的购物车快照
     */
    @Transactional
    public CartView addItem(long userId, CartItemAddRequest request) {
        requirePositiveId(userId, "userId");
        if (request == null) {
            throw CartException.badRequest("Cart request is required.");
        }
        if (request.itemId() == null || request.itemId() <= 0) {
            throw CartException.badRequest("itemId is required.");
        }
        int quantity = requireQuantity(request.quantity());
        long itemId = request.itemId();

        CartRepository.ItemTarget target =
                cartRepository.findItem(itemId).orElseThrow(() -> CartException.notFound("Menu item not found."));
        if (!target.available()) {
            throw CartException.conflict("Menu item is not available.");
        }

        OptionalInt existingQuantity = cartRepository.findQuantityForUpdate(userId, itemId);
        if (existingQuantity.isPresent()) {
            int mergedQuantity = existingQuantity.getAsInt() + quantity;
            if (mergedQuantity > MAX_QUANTITY) {
                throw CartException.conflict("Cart item quantity cannot exceed 99.");
            }
            if (cartRepository.updateQuantity(userId, itemId, mergedQuantity) != 1) {
                throw CartException.conflict("Cart item was modified concurrently.");
            }
        } else if (cartRepository.insert(userId, itemId, quantity) != 1) {
            throw new IllegalStateException("Cart item row was not inserted.");
        }
        return buildView(userId, target.storeId());
    }

    /**
     * 将当前顾客拥有的购物车行数量设置为指定值。
     *
     * @param userId 顾客用户 ID
     * @param cartItemId 购物车行 ID
     * @param request 改量请求
     * @return 该购物车行所属门店的最新购物车快照
     */
    @Transactional
    public CartView updateItem(long userId, long cartItemId, CartItemUpdateRequest request) {
        requirePositiveId(userId, "userId");
        requirePositiveId(cartItemId, "cartItemId");
        if (request == null) {
            throw CartException.badRequest("Cart request is required.");
        }
        int quantity = requireQuantity(request.quantity());
        long storeId = requireOwnedStoreId(userId, cartItemId);
        if (cartRepository.updateQuantityById(cartItemId, userId, quantity) != 1) {
            throw CartException.notFound("Cart item not found.");
        }
        return buildView(userId, storeId);
    }

    /**
     * 删除当前顾客拥有的一行购物车项。
     *
     * @param userId 顾客用户 ID
     * @param cartItemId 购物车行 ID
     * @return 该购物车行所属门店的最新购物车快照
     */
    @Transactional
    public CartView removeItem(long userId, long cartItemId) {
        requirePositiveId(userId, "userId");
        requirePositiveId(cartItemId, "cartItemId");
        long storeId = requireOwnedStoreId(userId, cartItemId);
        if (cartRepository.deleteOwnedItem(cartItemId, userId) != 1) {
            throw CartException.notFound("Cart item not found.");
        }
        return buildView(userId, storeId);
    }

    /**
     * 清空当前顾客在指定门店的全部购物车项。
     *
     * @param userId 顾客用户 ID
     * @param storeId 门店 ID
     * @return 清空后的门店购物车快照
     */
    @Transactional
    public CartView clearCart(long userId, long storeId) {
        requirePositiveId(userId, "userId");
        requirePositiveId(storeId, "storeId");
        cartRepository.removeStoreCartItems(userId, storeId);
        return buildView(userId, storeId);
    }

    private long requireOwnedStoreId(long userId, long cartItemId) {
        OptionalLong storeId = cartRepository.findStoreIdForOwnedItem(cartItemId, userId);
        if (storeId.isEmpty()) {
            throw CartException.notFound("Cart item not found.");
        }
        return storeId.getAsLong();
    }

    private CartView buildView(long userId, long storeId) {
        CartRepository.StoreRef store =
                cartRepository.findStore(storeId).orElseThrow(() -> CartException.notFound("Store not found."));
        List<CartRepository.CartItemRow> rows = cartRepository.findStoreCartRows(userId, storeId, false);
        List<CartItemView> items = new ArrayList<>(rows.size());
        int totalQuantity = 0;
        BigDecimal subtotal = BigDecimal.ZERO.setScale(2, RoundingMode.UNNECESSARY);
        boolean hasUnavailableItems = false;
        for (CartRepository.CartItemRow row : rows) {
            BigDecimal lineTotal = lineTotal(row.unitPrice(), row.quantity());
            items.add(new CartItemView(
                    row.cartItemId(),
                    row.itemId(),
                    row.itemName(),
                    row.description(),
                    row.imageUrl(),
                    row.unitPrice(),
                    row.quantity(),
                    lineTotal,
                    row.available()));
            totalQuantity += row.quantity();
            subtotal = subtotal.add(lineTotal);
            hasUnavailableItems = hasUnavailableItems || !row.available();
        }
        return new CartView(
                store.storeId(), store.name(), store.open(), items, totalQuantity, subtotal, hasUnavailableItems);
    }

    private static BigDecimal lineTotal(BigDecimal unitPrice, int quantity) {
        return unitPrice.multiply(BigDecimal.valueOf(quantity)).setScale(2, RoundingMode.HALF_UP);
    }

    private static int requireQuantity(Integer quantity) {
        if (quantity == null || quantity < MIN_QUANTITY || quantity > MAX_QUANTITY) {
            throw CartException.badRequest("quantity must be between 1 and 99.");
        }
        return quantity;
    }

    private static void requirePositiveId(long value, String parameterName) {
        if (value <= 0) {
            throw CartException.badRequest("Invalid " + parameterName + ".");
        }
    }
}
