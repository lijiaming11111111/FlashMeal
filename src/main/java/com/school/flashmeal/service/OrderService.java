package com.school.flashmeal.service;

import com.github.pagehelper.PageInfo;
import com.school.flashmeal.vo.order.GetOrderVO;
import com.school.flashmeal.vo.order.PageOrderVO;

public interface OrderService {
    GetOrderVO getOrderById(Long id);

    PageInfo<PageOrderVO> pageOrder(Integer pageNum, Integer pageSize,Integer userId);

    Boolean updateOrderPaid(Long id,Integer userId);

    Boolean updateOrderCancel(Long id,Integer userId);
}
