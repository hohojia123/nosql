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
            return unauthorized(request, response, "缺少 Authorization: Bearer token");
        }

        String tokenKey = RedisKeys.token(token);
        Map<Object, Object> tokenData = redis.opsForHash().entries(tokenKey);
        if (tokenData.isEmpty()) {
            return unauthorized(request, response, "登录已过期，请重新登录");
        }

        // 滑动续期：token 和 user->token 两个 key 一起续
        long tokenTtlSeconds = authProperties.getTokenTtlSeconds();
        redis.expire(tokenKey, tokenTtlSeconds, TimeUnit.SECONDS);
        Object userIdValue = tokenData.get("userId");
        if (userIdValue == null) {
            return unauthorized(request, response, "登录状态异常，请重新登录");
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
        return header.trim();
    }

    /**
     * 未登录处理：
     * 浏览器直接访问页面级接口（Accept 含 text/html）时 302 到登录页；
     * fetch/XHR 请求仍返回 HTTP 200 + 业务码 401 的 JSON，由前端统一跳转。
     */
    private boolean unauthorized(HttpServletRequest request, HttpServletResponse response, String message) throws Exception {
        String accept = request.getHeader("Accept");
        if (accept != null && accept.contains("text/html")) {
            response.sendRedirect("/login.html");
            return false;
        }

        response.setStatus(HttpServletResponse.SC_OK);
        response.setCharacterEncoding("UTF-8");
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write(jsonMapper.writeValueAsString(Result.error(401, message)));
        return false;
    }
}
