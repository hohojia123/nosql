package com.example.nosql.interceptor;

import com.example.nosql.common.RedisKeys;
import com.example.nosql.common.Result;
import com.example.nosql.config.AuthProperties;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.servlet.HandlerInterceptor;
import tools.jackson.databind.json.JsonMapper;

import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * 场景 1 的核心：所有受保护接口先查 Redis 里的 token，查不到直接返回 401，不碰 MySQL。
 * 每次访问重置 TTL，实现「滑动续期」。
 */
@Component
public class AuthInterceptor implements HandlerInterceptor {

    private static final String AUTHORIZATION = "Authorization";
    private static final String BEARER_PREFIX = "Bearer ";

    private final StringRedisTemplate redis;
    private final JsonMapper jsonMapper;
    private final AuthProperties authProperties;

    public AuthInterceptor(StringRedisTemplate redis,
                           JsonMapper jsonMapper,
                           AuthProperties authProperties) {
        this.redis = redis;
        this.jsonMapper = jsonMapper;
        this.authProperties = authProperties;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        // 预检请求直接放行
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }

        String token = extractToken(request.getHeader(AUTHORIZATION));
        if (!StringUtils.hasText(token)) {
            return unauthorized(response, "缺少 Authorization: Bearer token");
        }

        String tokenKey = RedisKeys.token(token);
        Map<Object, Object> tokenData = redis.opsForHash().entries(tokenKey);
        if (tokenData.isEmpty()) {
            return unauthorized(response, "登录已过期，请重新登录");
        }

        // 滑动续期：token 和 user->token 两个 key 一起续
        long tokenTtlSeconds = authProperties.getTokenTtlSeconds();
        redis.expire(tokenKey, tokenTtlSeconds, TimeUnit.SECONDS);
        Object userIdValue = tokenData.get("userId");
        if (userIdValue == null) {
            return unauthorized(response, "登录状态异常，请重新登录");
        }
        Long userId = Long.valueOf(String.valueOf(userIdValue));
        redis.expire(RedisKeys.userToken(userId), tokenTtlSeconds, TimeUnit.SECONDS);

        // 把登录信息挂到 request 上，Controller 里直接取，不用再查 Redis / MySQL
        request.setAttribute("userId", userId);
        request.setAttribute("phone", tokenData.get("phone"));
        request.setAttribute("token", token);
        return true;
    }

    private String extractToken(String header) {
        if (!StringUtils.hasText(header)) {
            return null;
        }
        if (header.startsWith(BEARER_PREFIX)) {
            return header.substring(BEARER_PREFIX.length()).trim();
        }
        // 兼容直接传 token（前端调试方便），正式前端仍按 Bearer 传
        return header.trim();
    }

    /**
     * 与作业 1 约定一致：HTTP 状态仍是 200，业务码 401 写在响应体里。
     */
    private boolean unauthorized(HttpServletResponse response, String message) throws Exception {
        response.setStatus(HttpServletResponse.SC_OK);
        response.setCharacterEncoding("UTF-8");
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write(jsonMapper.writeValueAsString(Result.error(401, message)));
        return false;
    }
}
