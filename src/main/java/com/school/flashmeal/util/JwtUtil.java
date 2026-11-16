package com.school.flashmeal.util;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

import javax.crypto.SecretKey;
import java.util.Date;
import java.util.Map;

public class JwtUtil {
    private static final String key = "LiJiaMing3613||1970502785||Aa,15868824857";
    private static final Long time = 60*60*1000*24L;
    private static final SecretKey KEY= Keys.hmacShaKeyFor(key.getBytes());

    public static String creatJwt(Map<String,Object> keyMap){
        return Jwts.builder()
                .claims(keyMap)         //返回JSON格式
                .issuedAt(new Date())   //什么时候产生
                .expiration(new Date(System.currentTimeMillis()+time))      //什么时候结束
                .signWith(KEY)          //使用HMAC签名加密
                .compact();
    }

    /** JWT 有效期的毫秒数，Redis 里存 token 时拿它做 TTL */
    public static long getExpirationMillis(){
        return time;
    }

    public static Claims parseJwt(String token){
        return Jwts.parser()
                .verifyWith(KEY)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }
}
