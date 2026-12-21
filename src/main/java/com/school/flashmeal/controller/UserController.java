package com.school.flashmeal.controller;

import com.github.pagehelper.PageInfo;
import com.school.flashmeal.common.Result;
import com.school.flashmeal.dto.user.CreateUserDTO;
import com.school.flashmeal.dto.user.ListUsersDTO;
import com.school.flashmeal.dto.user.LoginUserDTO;
import com.school.flashmeal.dto.user.UpdateUserDTO;
import com.school.flashmeal.service.UserService;
import com.school.flashmeal.vo.user.GetUserByIdVO;
import com.school.flashmeal.vo.user.ListUsersVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/users")
@Tag(name = "用户管理", description = "用户相关接口，包括增删改查、登录等操作")
public class UserController {

    @Autowired
    private UserService userService;

    @GetMapping
    @Operation(summary = "分页查询用户列表", description = "支持分页查询用户信息")
    public Result<PageInfo<ListUsersVO>> listUsers(@Parameter(description = "页码，默认为1") @RequestParam(defaultValue = "1") Integer pageNum,
                                                   @Parameter(description = "每页数量，默认为10") @RequestParam(defaultValue = "10") Integer pageSize){
        PageInfo<ListUsersVO> pageInfo = userService.listUsers(pageNum,pageSize);
        return Result.success(pageInfo);
    }

    @GetMapping("/{id}")
    @Operation(summary = "根据ID查询用户", description = "根据用户ID获取用户详细信息")
    public Result<GetUserByIdVO> getUserById(@Parameter(description = "用户ID") @PathVariable Integer id){
        return Result.success(userService.getUserById(id));
    }

    @PostMapping
    @Operation(summary = "注册用户", description = "新增一个用户账号")
    public Result<String> createUser(@RequestBody @Valid CreateUserDTO createUserDTO){
        return Result.success("新增用户成功",userService.createUser(createUserDTO));
    }

    @PutMapping("/{id}")
    @Operation(summary = "更新用户信息", description = "根据ID更新用户信息")
    public Result<Boolean> updateUser(@Parameter(description = "用户ID") @PathVariable Integer id, @RequestBody @Valid UpdateUserDTO updateUserDTO){
        return Result.success(userService.updateUser(id,updateUserDTO));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "删除用户", description = "根据ID删除用户")
    public Result<Boolean> deleteUser(@Parameter(description = "用户ID") @PathVariable Integer id){
        return Result.success(userService.deleteUser(id));
    }

    @PostMapping("/login")
    @Operation(summary = "用户登录", description = "用户登录并返回JWT Token")
    public Result<String> login(@RequestBody @Valid LoginUserDTO loginUserDTO){
        return Result.success(userService.login(loginUserDTO));
    }

    @PostMapping("/logout")
    @Operation(summary = "退出登录", description = "清除当前用户的登录 token")
    public Result<Boolean> logout(){
        userService.logout();
        return Result.success("退出登录成功", true);
    }
}