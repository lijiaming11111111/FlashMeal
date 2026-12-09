package com.school.flashmeal.service.impl;

import com.github.pagehelper.PageHelper;
import com.github.pagehelper.PageInfo;
import com.school.flashmeal.common.BusinessException;
import com.school.flashmeal.enums.order.OrderStatus;
import com.school.flashmeal.mapper.DishMapper;
import com.school.flashmeal.mapper.OrderMapper;
import com.school.flashmeal.service.OrderService;
import com.school.flashmeal.vo.order.GetOrderVO;
import com.school.flashmeal.vo.order.PageOrderVO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class OrderServiceImpl implements OrderService {

    @Autowired
    private OrderMapper orderMapper;

    @Autowired
    private DishMapper dishMapper;


    @Override
    public GetOrderVO getOrderById(Long id) {
        return orderMapper.getOrderById(id);
    }

    @Override
    public PageInfo<PageOrderVO> pageOrder(Integer pageNum, Integer pageSize,Integer userId) {
        PageHelper.startPage(pageNum, pageSize);
        List<PageOrderVO> pageOrder= orderMapper.pageOrder(userId);
        return new PageInfo<>(pageOrder);
    }

    @Override
    @Transactional
    public Boolean updateOrderPaid(Long id, Integer userId) {
        GetOrderVO order = orderMapper.getOrderById(id);
        if (order == null) {
            throw new BusinessException("没有这个订单");
        }
        // userId 是 Integer，订单里的 userId 是 Long，必须按数值比较，不能直接 equals
        if (userId == null || !order.getUserId().equals(Long.valueOf(userId))) {
            throw new BusinessException("无权操作此订单");
        }
        if (order.getStatus() == OrderStatus.PAID) {
            throw new BusinessException("订单已支付");
        }
        if (order.getStatus() == OrderStatus.CANCEL) {
            throw new BusinessException("订单已取消");
        }
        // 原子更新：并发支付/取消时只有一方能成功
        if (!Boolean.TRUE.equals(orderMapper.payOrderIfUnpaid(id, userId))) {
            throw new BusinessException("订单状态已变化，请刷新后重试");
        }
        return true;
    }

    @Override
    @Transactional
    public Boolean updateOrderCancel(Long id, Integer userId) {
        GetOrderVO order = orderMapper.getOrderById(id);

        if (order == null) {
            throw new BusinessException("订单不存在");
        }
        if (userId == null || !order.getUserId().equals(Long.valueOf(userId))) {
            throw new BusinessException("无权操作此订单");
        }
        if (order.getStatus() == OrderStatus.PAID) {
            throw new BusinessException("已支付的订单无法取消");
        }
        if (order.getStatus() == OrderStatus.CANCEL) {
            throw new BusinessException("订单已取消");
        }
        // 先原子抢占“取消”状态，成功后再回补库存；
        // 失败说明已被其他请求处理，避免库存加两次
        if (!Boolean.TRUE.equals(orderMapper.cancelOrderIfUnpaid(id, userId))) {
            throw new BusinessException("订单状态已变化，请刷新后重试");
        }
        dishMapper.increaseStock(order.getDishId());
        return true;
    }
}
