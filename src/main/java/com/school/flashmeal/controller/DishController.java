package com.school.flashmeal.controller;

import com.github.pagehelper.PageInfo;
import com.school.flashmeal.common.PageResult;
import com.school.flashmeal.common.Result;
import com.school.flashmeal.context.BaseContext;
import com.school.flashmeal.dto.dish.CreateDishDTO;
import com.school.flashmeal.dto.dish.UpdateDishDTO;
import com.school.flashmeal.service.DishService;
import com.school.flashmeal.vo.dish.GetDishByIdVO;
import com.school.flashmeal.vo.dish.PageDishVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;



@RestController
@RequestMapping("/dish")
@Tag(name = "菜品管理", description = "菜品相关接口，包括增删改查、下单等操作")
public class DishController {

    @Autowired
    private DishService dishService;

    @PostMapping
    @Operation(summary = "创建菜品", description = "新增一个菜品")
    public Result<String> createDish(@RequestBody @Valid CreateDishDTO createDishDTO){
        return Result.success(dishService.createDish(createDishDTO));
    }

    @GetMapping
    @Operation(summary = "分页查询菜品列表", description = "支持分页查询菜品信息")
    public Result<PageResult<PageDishVO>> pageDish(
            @Parameter(description = "页码，默认为1") @RequestParam(defaultValue = "1") Integer pageNum,
            @Parameter(description = "每页数量，默认为10") @RequestParam(defaultValue = "10") Integer pageSize){
        return Result.success(dishService.pageDish(pageNum,pageSize));
    }

    @GetMapping("/{id}")
    @Operation(summary = "根据ID查询菜品", description = "根据菜品ID获取菜品详细信息")
    public Result<GetDishByIdVO> getDishById(@Parameter(description = "菜品ID") @PathVariable Integer id){
        return Result.success(dishService.getDishById(id));
    }

    @PutMapping("/{id}")
    @Operation(summary = "更新菜品信息", description = "根据ID更新菜品信息")
    public Result<Boolean> updateDish(@Parameter(description = "菜品ID") @PathVariable Integer id, @RequestBody @Valid UpdateDishDTO updateDishDTO){
        return Result.success(dishService.updateDish(id,updateDishDTO));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "删除菜品", description = "根据ID删除菜品")
    public Result<Boolean> deleteDish(@Parameter(description = "菜品ID") @PathVariable Integer id){
        return Result.success(dishService.deleteDish(id));
    }

    @PostMapping("/{dishId}/order")
    @Operation(summary = "下单购买菜品", description = "用户下单购买指定菜品，使用分布式锁防止超卖")
    public Result<Long> orderDish(@Parameter(description = "菜品ID") @PathVariable Long dishId){
        Integer userId = BaseContext.getCurrentUserId();
        return Result.success(dishService.orderDish(dishId,userId));
    }
}