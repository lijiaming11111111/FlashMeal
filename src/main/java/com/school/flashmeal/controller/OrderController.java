package com.school.flashmeal.controller;

import com.github.pagehelper.PageInfo;
import com.school.flashmeal.common.Result;
import com.school.flashmeal.context.BaseContext;
import com.school.flashmeal.entity.Order;
import com.school.flashmeal.service.OrderService;
import com.school.flashmeal.vo.order.GetOrderVO;
import com.school.flashmeal.vo.order.PageOrderVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/order")
@Tag(name = "订单管理", description = "订单相关接口，包括查询、支付、取消等操作")
public class OrderController {

    @Autowired
    private OrderService orderService;

    @GetMapping("/{id}")
    @Operation(summary = "根据ID查询订单", description = "根据订单ID获取订单详细信息")
    public Result<GetOrderVO> getOrderById(@Parameter(description = "订单ID") @PathVariable Long id) {
        return Result.success("查询成功",orderService.getOrderById(id));
    }

    @GetMapping
    @Operation(summary = "分页查询当前用户订单", description = "获取当前登录用户的订单列表，支持分页")
    public Result<PageInfo<PageOrderVO>> pageOrder(
            @Parameter(description = "页码，默认为1") @RequestParam(defaultValue = "1") Integer pageNum,
            @Parameter(description = "每页数量，默认为10") @RequestParam(defaultValue = "10") Integer pageSize) {
        Integer userId = BaseContext.getCurrentUserId();
        return Result.success("查询成功",orderService.pageOrder(pageNum,pageSize,userId));
    }

    @PutMapping("/paid/{id}")
    @Operation(summary = "支付订单", description = "将未支付订单状态改为已支付")
    public Result<Boolean> updateOrderPaid(@Parameter(description = "订单ID") @PathVariable Long id) {
        Integer userId = BaseContext.getCurrentUserId();
        return Result.success("修改成功",orderService.updateOrderPaid(id,userId));
    }

    @PutMapping("/cancel/{id}")
    @Operation(summary = "取消订单", description = "取消未支付订单并恢复库存")
    public Result<Boolean> updateOrderCancel(@Parameter(description = "订单ID") @PathVariable Long id) {
        Integer userId = BaseContext.getCurrentUserId();
        return Result.success("修改成功",orderService.updateOrderCancel(id,userId));
    }
}