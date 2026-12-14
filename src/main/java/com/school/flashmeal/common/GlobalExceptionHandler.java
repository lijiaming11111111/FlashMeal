package com.school.flashmeal.common;

import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import java.util.stream.Collectors;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    //用户异常
    @ExceptionHandler(BusinessException.class)
    public Result<String> handleBusinessException(BusinessException e) {
        log.warn("业务异常：{}", e.getMessage());
        return Result.error(e.getMessage());
    }

    //登录异常
    @ExceptionHandler(UnauthorizedException.class)
    public Result<String> handleUnauthorizedException(UnauthorizedException e) {
        log.warn("鉴权异常：{}", e.getMessage());
        return Result.error(401,e.getMessage());
    }

    //字段校验异常
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public Result<String> handleMethodArgumentNotValidException(MethodArgumentNotValidException e) {
        String msg = e.getBindingResult()
                .getFieldErrors()
                .stream()
                .map(f -> f.getField()+":"+f.getDefaultMessage())
                .collect(Collectors.joining(","));
        log.warn("参数校验异常：{}", msg);
        return Result.error(400,msg);
    }

    //上传文件超过 spring.servlet.multipart 限制（在进入 Controller 前抛出）
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public Result<String> handleMaxUploadSizeExceededException(MaxUploadSizeExceededException e) {
        log.warn("上传文件过大：{}", e.getMessage());
        return Result.error(400, "文件大小不能超过 5MB");
    }

    @ExceptionHandler(Exception.class)
    public Result<String> handleException(Exception e) {
        // 传了 e 作为最后一个参数，logback 会把完整堆栈打印到控制台
        log.error("未捕获异常：{}", e.getMessage(), e);
        // 不要把内部异常信息（SQL、堆栈、Redis 地址等）返回给客户端
        return Result.error("系统繁忙，请稍后再试");
    }

}
