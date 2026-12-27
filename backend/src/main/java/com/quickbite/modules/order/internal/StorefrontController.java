package com.quickbite.modules.order.internal;

import com.quickbite.platform.api.ApiException;
import com.quickbite.platform.api.ApiResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/**
 * 点餐门面公开只读接口：首页门店/菜品搜索与门店菜单浏览，无需登录即可访问。
 */
@RestController
@RequestMapping("/api/stores")
public class StorefrontController {

    private final StorefrontService storefrontService;

    /**
     * @param storefrontService 点餐门面只读查询服务
     */
    public StorefrontController(StorefrontService storefrontService) {
        this.storefrontService = storefrontService;
    }

    /**
     * 按城市与关键词搜索门店；关键词也会匹配可售菜品名称与描述。
     *
     * @param city 可选城市筛选
     * @param keyword 可选搜索关键词
     * @return 城市选项与命中门店
     */
    @GetMapping
    public ApiResponse<StoreSearchView> searchStores(
            @RequestParam(required = false) String city, @RequestParam(required = false) String keyword) {
        return ApiResponse.ok(storefrontService.searchStores(city, keyword));
    }

    /**
     * 查询门店公开资料与完整菜单。
     *
     * @param storeId 门店 ID
     * @return 门店菜单快照
     */
    @GetMapping("/{storeId}/menu")
    public ApiResponse<StoreMenuView> getStoreMenu(@PathVariable long storeId) {
        return ApiResponse.ok(storefrontService.getStoreMenu(storeId));
    }

    /**
     * 将门店查询业务异常转换为统一错误信封。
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
     * 将非法路径参数转换为 400 错误信封。
     *
     * @param exception 路径参数类型异常
     * @return 400 错误信封
     */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiResponse<Void>> handleInvalidRequest(MethodArgumentTypeMismatchException exception) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .contentType(MediaType.APPLICATION_JSON)
                .body(ApiResponse.error(40000, "Invalid request."));
    }
}
