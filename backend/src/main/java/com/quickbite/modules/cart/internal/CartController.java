package com.quickbite.modules.cart.internal;

import com.quickbite.modules.auth.AuthService;
import com.quickbite.platform.api.ApiException;
import com.quickbite.platform.api.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/**
 * 顾客门店购物车接口：查询本店购物车、加购、改量、删行与清空。
 *
 * <p>全部接口要求当前会话为顾客角色，且只操作当前顾客自己的 {@code cart_item} 行；
 * 购物车按 {@code menu_item -> menu_category.store_id} 归属隔离到单个门店。
 */
@RestController
@RequestMapping("/api/cart")
public class CartController {

    private final AuthService authService;
    private final CartService cartService;

    /**
     * @param authService 会话认证服务
     * @param cartService 购物车事务服务
     */
    public CartController(AuthService authService, CartService cartService) {
        this.authService = authService;
        this.cartService = cartService;
    }

    /**
     * 查询当前顾客在指定门店的购物车快照。
     *
     * @param storeId 门店 ID
     * @param request 当前 HTTP 请求
     * @return 单店购物车快照
     */
    @GetMapping
    public ApiResponse<CartView> getCart(@RequestParam long storeId, HttpServletRequest request) {
        long customerId = requireCustomerId(request);
        return ApiResponse.ok(cartService.getCart(customerId, storeId));
    }

    /**
     * 向购物车加入菜品；同一菜品已存在时累加数量。
     *
     * @param body 加购请求
     * @param request 当前 HTTP 请求
     * @return 加购后的单店购物车快照
     */
    @PostMapping("/items")
    public ApiResponse<CartView> addItem(
            @RequestBody(required = false) CartItemAddRequest body, HttpServletRequest request) {
        long customerId = requireCustomerId(request);
        return ApiResponse.ok(cartService.addItem(customerId, body));
    }

    /**
     * 修改当前顾客某一行购物车项的数量。
     *
     * @param cartItemId 购物车行 ID
     * @param body 改量请求
     * @param request 当前 HTTP 请求
     * @return 该行所属门店的最新购物车快照
     */
    @PatchMapping("/items/{cartItemId}")
    public ApiResponse<CartView> updateItem(
            @PathVariable long cartItemId,
            @RequestBody(required = false) CartItemUpdateRequest body,
            HttpServletRequest request) {
        long customerId = requireCustomerId(request);
        return ApiResponse.ok(cartService.updateItem(customerId, cartItemId, body));
    }

    /**
     * 删除当前顾客的一行购物车项。
     *
     * @param cartItemId 购物车行 ID
     * @param request 当前 HTTP 请求
     * @return 该行所属门店的最新购物车快照
     */
    @DeleteMapping("/items/{cartItemId}")
    public ApiResponse<CartView> removeItem(@PathVariable long cartItemId, HttpServletRequest request) {
        long customerId = requireCustomerId(request);
        return ApiResponse.ok(cartService.removeItem(customerId, cartItemId));
    }

    /**
     * 清空当前顾客在指定门店的全部购物车项。
     *
     * @param storeId 门店 ID
     * @param request 当前 HTTP 请求
     * @return 清空后的门店购物车快照
     */
    @DeleteMapping
    public ApiResponse<CartView> clearCart(@RequestParam long storeId, HttpServletRequest request) {
        long customerId = requireCustomerId(request);
        return ApiResponse.ok(cartService.clearCart(customerId, storeId));
    }

    /**
     * 将认证与购物车业务异常转换为统一错误信封。
     *
     * @param exception 平台业务异常
     * @return 对应 HTTP 状态与错误信封
     */
    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ApiResponse<Void>> handleBusinessException(ApiException exception) {
        return ResponseEntity.status(exception.status())
                .contentType(MediaType.APPLICATION_JSON)
                .body(ApiResponse.error(exception.code(), exception.getMessage()));
    }

    /**
     * 将畸形 JSON、非法路径参数或缺失查询参数转换为 400 错误信封。
     *
     * @param exception 请求解析异常
     * @return 400 错误信封
     */
    @ExceptionHandler({
        HttpMessageNotReadableException.class,
        MethodArgumentTypeMismatchException.class,
        MissingServletRequestParameterException.class
    })
    public ResponseEntity<ApiResponse<Void>> handleInvalidRequest(Exception exception) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .contentType(MediaType.APPLICATION_JSON)
                .body(ApiResponse.error(40000, "Invalid request."));
    }

    private long requireCustomerId(HttpServletRequest request) {
        return authService.requireCustomerId(request.getSession(false));
    }
}
