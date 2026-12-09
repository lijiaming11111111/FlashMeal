package com.school.flashmeal.mapper;

import com.school.flashmeal.entity.Dish;
import com.school.flashmeal.vo.dish.DishToolVO;
import com.school.flashmeal.vo.dish.GetDishByIdVO;
import com.school.flashmeal.vo.dish.PageDishVO;
import org.apache.ibatis.annotations.*;

import java.util.List;

@Mapper
public interface DishMapper {
    @Insert("INSERT INTO dish(name,price,stock,image,category,description," +
            "status,create_time) " +
            "VALUES (#{name},#{price},#{stock},#{image},#{category}," +
            "#{description},#{dishStatus.code},#{createTime})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    void insertDish(Dish dish);

    // 数据库列叫 status，VO 字段叫 dishStatus，用别名映射
    @Select("SELECT id,name,price,image,category,description,status AS dish_status FROM dish")
    List<PageDishVO> pageDish();

    @Select("SELECT id,name,price,image,category,description,status AS dish_status FROM dish WHERE id = #{id}")
    GetDishByIdVO getDishById(Integer id);

    @Update("update dish SET name=#{name},price=#{price}," +
            "image=#{image},category=#{category}," +
            "description=#{description},status=#{dishStatus.code},update_time=#{updateTime} WHERE id = #{id}")
    Boolean updateDish(Dish dish);

    @Delete("DELETE FROM dish WHERE id=#{id}")
    Boolean deleteDish(Integer id);

    @Select("SELECT id,name,price,stock,image,category,description," +
            "status AS dish_status,create_time,update_time FROM dish WHERE id = #{id}")
    Dish selectDishById(Long id);

    // 原子扣减：库存大于 0 且在售才允许扣，避免“查询时在售、扣减前被下架”的竞态
    @Update("UPDATE dish SET stock = stock - 1 WHERE id = #{id} AND stock > 0 AND status = 1")
    Boolean decreaseStock(Long id);

    @Update("UPDATE dish SET stock = stock + 1 where id=#{id}")
    Boolean increaseStock(Long dishId);

    /**
     * 查询在售菜品，供 AI 工具使用。
     *
     * 为什么不复用 pageDish()？
     * - pageDish() 没有关键词/分类过滤，也没有 stock；
     * - 它依赖 PageHelper 的 ThreadLocal，工具调用线程不一定和 Web 请求线程一致，
     *   容易把分页状态串到别的查询上。这里用显式 LIMIT 更可控。
     */
    @Select("""
            <script>
            SELECT id, name, price, stock, category, description
            FROM dish
            WHERE status = #{status}
            <if test="keyword != null and keyword != ''">
                AND (name LIKE CONCAT('%', #{keyword}, '%')
                     OR category LIKE CONCAT('%', #{keyword}, '%')
                     OR description LIKE CONCAT('%', #{keyword}, '%'))
            </if>
            <if test="category != null and category != ''">
                AND category = #{category}
            </if>
            ORDER BY id
            LIMIT #{limit}
            </script>
            """)
    List<DishToolVO> searchOnSaleDishes(@Param("status") Integer status,
                                        @Param("keyword") String keyword,
                                        @Param("category") String category,
                                        @Param("limit") int limit);

    /**
     * 按 id 查询单个在售菜品。
     * 注意 status 由调用方传入 DishStatus.GROUNDING.getCode()，不要在 SQL 里写死 1。
     */
    @Select("SELECT id, name, price, stock, category, description " +
            "FROM dish WHERE id = #{id} AND status = #{status}")
    DishToolVO getOnSaleDishById(@Param("id") Integer id,
                                 @Param("status") Integer status);

}
