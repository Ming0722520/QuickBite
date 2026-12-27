package com.quickbite.modules.order.internal;

import com.quickbite.platform.api.ApiException;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 当前顾客订单列表查询服务。
 */
@Service
public class CustomerOrderService {

    private final CustomerOrderRepository customerOrderRepository;

    /**
     * @param customerOrderRepository 顾客订单只读查询仓储
     */
    public CustomerOrderService(CustomerOrderRepository customerOrderRepository) {
        this.customerOrderRepository = customerOrderRepository;
    }

    /**
     * 查询当前顾客账号下全部订单，按最新下单优先返回。
     *
     * @param userId 当前顾客用户 ID
     * @return 顾客订单摘要列表
     */
    @Transactional(readOnly = true)
    public List<CustomerOrderSummaryView> listOrders(long userId) {
        if (userId <= 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, 40000, "Invalid userId.");
        }
        return customerOrderRepository.listByUser(userId);
    }
}
