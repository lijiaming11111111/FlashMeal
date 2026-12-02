package com.school.flashmeal.service.impl;

import com.github.pagehelper.PageHelper;
import com.github.pagehelper.PageInfo;
import com.school.flashmeal.common.BusinessException;
import com.school.flashmeal.common.PageResult;
import com.school.flashmeal.dto.dish.CreateDishDTO;
import com.school.flashmeal.dto.dish.UpdateDishDTO;
import com.school.flashmeal.entity.Dish;
import com.school.flashmeal.entity.Order;
import com.school.flashmeal.enums.order.OrderStatus;
import com.school.flashmeal.mapper.DishMapper;
import com.school.flashmeal.mapper.OrderMapper;
import com.school.flashmeal.service.DishService;
import com.school.flashmeal.util.RedisLockUtil;
import com.school.flashmeal.vo.dish.GetDishByIdVO;
import com.school.flashmeal.vo.dish.PageDishVO;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class DishServiceImpl implements DishService {

    @Autowired
    private DishMapper dishMapper;

    @Autowired
    private OrderMapper orderMapper;

    @Autowired
    private RedisLockUtil redisLockUtil;

    @Override
    @Transactional  //必须得整个业务完成才算完成 例：有两个sql一个成功一个失败则算作全部失败
    public String createDish(CreateDishDTO createDishDTO) {
        Dish dish = new Dish();
        BeanUtils.copyProperties(createDishDTO,dish);
        dish.setCreateTime(LocalDateTime.now());
        dishMapper.insertDish(dish);
        return "新增成功";
    }

    @Override
    public PageResult<PageDishVO> pageDish(Integer pageNum, Integer pageSize) {
        PageHelper.startPage(pageNum,pageSize);
        List<PageDishVO> pages=dishMapper.pageDish();
        return new PageResult<>(pageSize,pages);
    }

    @Override
    public GetDishByIdVO getDishById(Integer id) {
        return dishMapper.getDishById(id);
    }

    @Override
    @Transactional
    public Boolean updateDish(Integer id,UpdateDishDTO updateDishDTO) {
        Dish dish = new Dish();
        dish.setId(id);
        dish.setUpdateTime(LocalDateTime.now());
        BeanUtils.copyProperties(updateDishDTO,dish);
        return dishMapper.updateDish(dish);
    }

    @Override
    @Transactional
    public Boolean deleteDish(Integer id) {
        return dishMapper.deleteDish(id);
    }

    @Override
    @Transactional
    public Long orderDish(Long dishId, Integer userId) {
        String lockKey = "dish:lock:" + dishId;
        boolean locked = redisLockUtil.tryLock(lockKey,5,30);
        if (!locked) {
            throw new BusinessException("系统超时");
        }

        try {
            Dish dish = dishMapper.selectDishById(dishId);

            if (dish==null){
                throw new BusinessException("菜品不存在");
            }

            if (dish.getStock() == null || dish.getStock() <= 0){
                throw new BusinessException("库存不足");
            }

            // 以数据库原子 UPDATE 的受影响行数为准，避免 SELECT 预检查后并发扣减导致的超卖
            if (!Boolean.TRUE.equals(dishMapper.decreaseStock(dishId))) {
                throw new BusinessException("库存不足");
            }

            Order order = new Order();
            order.setUserId(Long.valueOf(userId));
            order.setDishId(dishId);
            order.setAmount(dish.getPrice());
            order.setStatus(OrderStatus.UNPAID);
            order.setCreateTime(LocalDateTime.now());
            orderMapper.insertOrder(order);
            return order.getId();
        }finally {
            redisLockUtil.unlock(lockKey);
        }
    }
}
