package com.school.flashmeal.mapper;

import com.school.flashmeal.entity.Order;
import com.school.flashmeal.vo.order.GetOrderVO;
import com.school.flashmeal.vo.order.PageOrderVO;
import org.apache.ibatis.annotations.*;

import java.util.List;

@Mapper
public interface OrderMapper {

    @Insert("INSERT INTO `order`(user_id,dish_id,amount,status,create_time,update_time) " +
            "VALUES (#{userId},#{dishId},#{amount},#{status.code},#{createTime},#{updateTime})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    void insertOrder(Order order);

    @Select("SELECT * FROM `order` WHERE id = #{id}")
    GetOrderVO getOrderById(Long id);

    @Select("SELECT * FROM `order` where user_id = #{userId}")
    List<PageOrderVO> pageOrder(Integer userId);

    @Update("UPDATE `order` SET status = 2 where id = #{id}")
    Boolean updateOrderCancel(Long id);

    @Update("UPDATE `order` SET status = 1 where id = #{id}")
    Boolean updateOrderPaid(Long id);
}
