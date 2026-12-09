package com.school.flashmeal.mapper;

import com.school.flashmeal.entity.Order;
import com.school.flashmeal.vo.order.GetOrderVO;
import com.school.flashmeal.vo.order.OrderToolVO;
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

    /**
     * 查询当前用户的订单列表，供 AI 工具使用。
     * 显式 LIMIT，不依赖 PageHelper 的 ThreadLocal。
     */
    @Select("""
            <script>
            SELECT o.id, o.dish_id, d.name AS dish_name,
                   o.amount, o.status, o.create_time, o.update_time
            FROM `order` o
            LEFT JOIN dish d ON o.dish_id = d.id
            WHERE o.user_id = #{userId}
            <if test="status != null">
                AND o.status = #{status}
            </if>
            ORDER BY o.id DESC
            LIMIT #{limit}
            </script>
            """)
    List<OrderToolVO> listOrdersByUser(@Param("userId") Integer userId,
                                       @Param("status") Integer status,
                                       @Param("limit") int limit);

    /**
     * 查询当前用户的单个订单。
     * 同时带 id 和 user_id，查不到就说明订单不存在或不属于当前用户。
     */
    @Select("""
            SELECT o.id, o.dish_id, d.name AS dish_name,
                   o.amount, o.status, o.create_time, o.update_time
            FROM `order` o
            LEFT JOIN dish d ON o.dish_id = d.id
            WHERE o.id = #{orderId} AND o.user_id = #{userId}
            """)
    OrderToolVO getOrderByIdForUser(@Param("orderId") Long orderId,
                                    @Param("userId") Integer userId);

    /**
     * 原子支付：只有本人、未支付的订单才能改成已支付。
     * 返回受影响行数，false 表示状态已变化或不是本人的订单。
     */
    @Update("UPDATE `order` SET status = 1, update_time = NOW() " +
            "WHERE id = #{id} AND user_id = #{userId} AND status = 0")
    Boolean payOrderIfUnpaid(@Param("id") Long id,
                             @Param("userId") Integer userId);

    /**
     * 原子取消：只有本人、未支付的订单才能改成已取消。
     * 先抢到状态变更，再回补库存，避免并发取消导致库存加两次。
     */
    @Update("UPDATE `order` SET status = 2, update_time = NOW() " +
            "WHERE id = #{id} AND user_id = #{userId} AND status = 0")
    Boolean cancelOrderIfUnpaid(@Param("id") Long id,
                                @Param("userId") Integer userId);
}
