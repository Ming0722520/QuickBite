package com.quickbite.modules.order.internal;

import com.quickbite.modules.auth.AuthService;
import com.quickbite.platform.api.ApiException;
import com.quickbite.platform.api.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 当前顾客订单列表接口，避免顾客通过订单 ID 手动查找订单。
 */
@RestController
@RequestMapping("/api/orders")
public class OrderController {

    private final AuthService authService;
    private final CustomerOrderService customerOrderService;

    /**
     * @param authService 会话认证服务
     * @param customerOrderService 顾客订单查询服务
     */
    public OrderController(AuthService authService, CustomerOrderService customerOrderService) {
        this.authService = authService;
        this.customerOrderService = customerOrderService;
    }

    /**
     * 获取当前登录顾客的全部订单摘要。
     *
     * @param request 当前 HTTP 请求
     * @return 当前顾客订单列表
     */
    @GetMapping
    public ApiResponse<List<CustomerOrderSummaryView>> listOrders(HttpServletRequest request) {
        long customerId = authService.requireCustomerId(request.getSession(false));
        return ApiResponse.ok(customerOrderService.listOrders(customerId));
    }

    /**
     * 将认证与订单查询异常转换为统一错误信封。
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
}
