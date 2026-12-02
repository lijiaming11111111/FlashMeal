package com.school.flashmeal.Interceptor;

import com.school.flashmeal.common.RedisKeyConstants;
import com.school.flashmeal.common.UnauthorizedException;
import com.school.flashmeal.context.BaseContext;
import com.school.flashmeal.util.JwtUtil;

import io.jsonwebtoken.Claims;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

@Slf4j
@Component
public class JwtInterceptor implements HandlerInterceptor {

    @Autowired
    private RedisTemplate<String, Object> redisTemplate;

    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        String token = request.getHeader("token");
        if (token ==null || token.isEmpty()){
            log.warn("请求未携带 token：{} {}", request.getMethod(), request.getRequestURI());
            throw new UnauthorizedException("未登录");
        }
        Claims claims;
        try {
            claims =JwtUtil.parseJwt(token);
        }catch (Exception e){
            // 签名不对 / token 过期 / 格式错误，把原因打到控制台
            log.warn("JWT 解析失败：{}", e.getMessage(), e);
            throw new UnauthorizedException("登录过期");
        }

        // 登录时存的结构是 login:token:userId{id} -> token，这里读出来比对
        Integer userId = claims.get("id", Integer.class);
        Object cachedToken = redisTemplate.opsForValue().get(RedisKeyConstants.LOGIN_TOKEN_USERID + userId);
        if (cachedToken == null || !token.equals(String.valueOf(cachedToken))){
            log.warn("Redis 中不存在有效 token，userId={}", userId);
            throw new UnauthorizedException("登录已失效，请重新登录");
        }
        BaseContext.setCurrentUserId(userId);
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
        // 请求结束必须清理，否则线程池复用会串到下一个请求
        BaseContext.removeCurrentUserId();
    }
}
