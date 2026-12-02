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
    public Boolean updateOrderPaid(Long id,Integer userId) {
        GetOrderVO order = orderMapper.getOrderById(id);
        if (order==null){
            throw new BusinessException("没有这个订单");
        }
//        if (!order.getUserId().equals(userId)) {
//            throw new BusinessException("无权操作此订单");
//        }
        if (order.getStatus() != OrderStatus.UNPAID){
            if (order.getStatus() == OrderStatus.PAID){
                throw new BusinessException("订单已支付");
            }else {
                throw new BusinessException("订单已取消");
            }
        }
        return orderMapper.updateOrderPaid(id);
    }

    @Override
    @Transactional
    public Boolean updateOrderCancel(Long id,Integer userId) {
        GetOrderVO order = orderMapper.getOrderById(id);

        if (order == null) {
            throw new BusinessException("订单不存在");
        }

//        if (!order.getUserId().equals(userId)) {
//            throw new BusinessException("无权操作此订单");
//        }

        if (order.getStatus() != OrderStatus.UNPAID) {
            if (order.getStatus() == OrderStatus.PAID) {
                throw new BusinessException("已支付的订单无法取消");
            } else {
                throw new BusinessException("订单已取消");
            }
        }
        dishMapper.increaseStock(order.getDishId());
        return orderMapper.updateOrderCancel(id);
    }
}
