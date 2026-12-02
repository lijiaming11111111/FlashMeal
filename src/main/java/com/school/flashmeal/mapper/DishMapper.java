package com.school.flashmeal.mapper;

import com.school.flashmeal.entity.Dish;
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

    @Update("UPDATE dish SET stock = stock - 1 WHERE id = #{id} AND stock > 0")
    Boolean decreaseStock(Long id);

    @Update("UPDATE dish SET stock = stock + 1 where id=#{id}")
    Boolean increaseStock(Long dishId);
}
