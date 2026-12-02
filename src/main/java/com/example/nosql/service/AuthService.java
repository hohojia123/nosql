package com.example.nosql.service;

import com.example.nosql.common.BusinessException;
import com.example.nosql.common.RedisKeys;
import com.example.nosql.config.AuthProperties;
import com.example.nosql.mapper.UserMapper;
import com.example.nosql.pojo.entity.User;
import com.example.nosql.pojo.vo.LoginVO;
import com.example.nosql.util.PasswordUtil;
import com.example.nosql.util.TokenUtil;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * 场景 1：登录 / 退出。
 * token 不存 JVM 内存，全部放 Redis，所以 8081 登录的 token 在 8082 也认。
 */
@Service
public class AuthService {

    private final UserMapper userMapper;
    private final StringRedisTemplate redis;
    private final AuthProperties authProperties;

    public AuthService(UserMapper userMapper,
                       StringRedisTemplate redis,
                       AuthProperties authProperties) {
        this.userMapper = userMapper;
        this.redis = redis;
        this.authProperties = authProperties;
    }

    public LoginVO  login(String phone, String rawPassword) {
        if (!hasText(phone) || !hasText(rawPassword)) {
            throw new BusinessException(400, "手机号和密码不能为空");
        }

        User user = userMapper.selectByPhone(phone.trim());
        if (user == null || !PasswordUtil.matches(rawPassword, user.getPassword())) {
            throw new BusinessException(401, "手机号或密码错误");
        }
        if (user.getStatus() == null || user.getStatus() != 1) {
            throw new BusinessException(403, "账号已被禁用");
        }

        // 顶号：同一用户旧 token 直接失效，auth:user:{userId} 始终指向最新 token
        String userKey = RedisKeys.userToken(user.getUserId());
        String oldToken = redis.opsForValue().get(userKey);
        if (oldToken != null) {
            redis.delete(RedisKeys.token(oldToken));
        }

        String token = TokenUtil.generate();
        String tokenKey = RedisKeys.token(token);
        long tokenTtlSeconds = authProperties.getTokenTtlSeconds();

        Map<String, String> tokenData = new LinkedHashMap<>();
        tokenData.put("userId", String.valueOf(user.getUserId()));
        tokenData.put("phone", user.getPhone());
        tokenData.put("loginAt", String.valueOf(System.currentTimeMillis()));
        redis.opsForHash().putAll(tokenKey, tokenData);
        redis.expire(tokenKey, tokenTtlSeconds, TimeUnit.SECONDS);

        redis.opsForValue().set(userKey, token, tokenTtlSeconds, TimeUnit.SECONDS);

        return new LoginVO(token, user.getUserId(), user.getNickname(), tokenTtlSeconds);
    }

    /**
     * 退出：DEL token，同一 token 再访问立即 401。
     * 只有 auth:user 仍指向本 token 时才删，避免把用户新登录的会话顶掉。
     */
    public void logout(String token, Long userId) {
        if (!hasText(token) || userId == null) {
            throw new BusinessException(400, "缺少登录信息");
        }

        String userKey = RedisKeys.userToken(userId);
        String currentToken = redis.opsForValue().get(userKey);
        if (token.equals(currentToken)) {
            redis.delete(userKey);
            redis.delete(RedisKeys.token(token));
        }
    }

    private boolean hasText(String value) {
        return value != null && !value.trim().isEmpty();
    }
}
