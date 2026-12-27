package com.quickbite.modules.order.internal;

import com.quickbite.modules.auth.AuthService;
import com.quickbite.modules.order.OrderDetail;
import com.quickbite.modules.order.OrderStateService;
import com.quickbite.platform.api.ApiException;
import com.quickbite.platform.api.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/**
 * 顾客订单接口：结算确认页预览、锁单、订单历史、订单详情、收银台付款与取消未付订单。
 *
 * <p>订单历史列表复用成员三已交付的 {@link CustomerOrderService}；{@code POST /api/orders}、
 * 结算确认页、订单详情、付款与取消由成员二订单与收银台流程维护。
 * {@code GET /api/orders/{orderId}/tracking} 与 {@code POST /api/orders/{orderId}/reviews}
 * 分别由履约追踪与评价控制器独立维护；本控制器只提供订单基础信息与顾客侧状态写入。
 */
@RestController
@RequestMapping("/api/orders")
public class OrderController {

    private final AuthService authService;
    private final CustomerOrderService customerOrderService;
    private final OrderService orderService;
    private final OrderStateService orderStateService;

    /**
     * @param authService 会话认证服务
     * @param customerOrderService 顾客订单摘要查询服务（成员三实现）
     * @param orderService 订单锁单与详情查询服务
     * @param orderStateService 订单付款与取消状态流转服务
     */
    public OrderController(
            AuthService authService,
            CustomerOrderService customerOrderService,
            OrderService orderService,
            OrderStateService orderStateService) {
        this.authService = authService;
        this.customerOrderService = customerOrderService;
        this.orderService = orderService;
        this.orderStateService = orderStateService;
    }

    /**
     * 确认页锁单：写入待支付订单、明细与收货快照并清空当前门店购物车。
     *
     * @param body 锁单请求
     * @param request 当前 HTTP 请求
     * @return 201 状态下的新订单快照
     */
    @PostMapping
    public ResponseEntity<ApiResponse<OrderDetail>> createOrder(
            @RequestBody(required = false) CreateOrderRequest body, HttpServletRequest request) {
        long customerId = requireCustomerId(request);
        OrderDetail order = orderService.createOrder(customerId, body);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(order));
    }

    /**
     * 获取当前登录顾客的全部订单摘要（复用成员三订单历史实现）。
     *
     * @param request 当前 HTTP 请求
     * @return 当前顾客订单摘要列表
     */
    @GetMapping
    public ApiResponse<List<CustomerOrderSummaryView>> listOrders(HttpServletRequest request) {
        long customerId = requireCustomerId(request);
        return ApiResponse.ok(customerOrderService.listOrders(customerId));
    }

    /**
     * 读取结算确认页快照：本店购物车、金额汇总与顾客收货地址。
     *
     * @param storeId 门店 ID
     * @param request 当前 HTTP 请求
     * @return 结算确认页快照
     */
    @GetMapping("/checkout-preview")
    public ApiResponse<CheckoutPreviewView> getCheckoutPreview(@RequestParam long storeId, HttpServletRequest request) {
        long customerId = requireCustomerId(request);
        return ApiResponse.ok(orderService.getCheckoutPreview(customerId, storeId));
    }

    /**
     * 查询当前顾客拥有的一张订单。
     *
     * @param orderId 订单 ID
     * @param request 当前 HTTP 请求
     * @return 订单快照
     */
    @GetMapping("/{orderId}")
    public ApiResponse<OrderDetail> getOrder(@PathVariable long orderId, HttpServletRequest request) {
        long customerId = requireCustomerId(request);
        return ApiResponse.ok(orderService.getOrder(customerId, orderId));
    }

    /**
     * 收银台付款：未支付订单由 {@code PENDING_PAYMENT} 推进到 {@code PAID}。
     *
     * @param orderId 订单 ID
     * @param body 付款请求
     * @param request 当前 HTTP 请求
     * @return 付款后的订单快照
     */
    @PostMapping("/{orderId}/pay")
    public ApiResponse<OrderDetail> payOrder(
            @PathVariable long orderId,
            @RequestBody(required = false) PayOrderRequest body,
            HttpServletRequest request) {
        long customerId = requireCustomerId(request);
        String paymentMethod = body == null ? null : body.paymentMethod();
        return ApiResponse.ok(orderStateService.payOrder(customerId, orderId, paymentMethod));
    }

    /**
     * 取消未付订单：{@code PENDING_PAYMENT} 推进到 {@code CANCELLED}。
     *
     * @param orderId 订单 ID
     * @param request 当前 HTTP 请求
     * @return 取消后的订单快照
     */
    @PostMapping("/{orderId}/cancel")
    public ApiResponse<OrderDetail> cancelOrder(@PathVariable long orderId, HttpServletRequest request) {
        long customerId = requireCustomerId(request);
        return ApiResponse.ok(orderStateService.cancelOrder(customerId, orderId));
    }

    /**
     * 将认证与订单业务异常转换为统一错误信封。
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
