package com.example.nosql.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 登录相关配置，对应 application.yml 的 auth 节点。
 * whitelist 是 Token 拦截器的白名单：这些路径不校验 token，直接放行。
 */
@Data
@Component
@ConfigurationProperties(prefix = "auth")
public class AuthProperties {

    /** token 有效期，每次访问续期 */
    private long tokenTtlSeconds = 1800;

    /**
     * 免登录白名单。登录接口、错误页、前端静态资源必须放行，
     * 否则浏览器连登录页和 JS 都加载不了。
     */
    private List<String> whitelist = new ArrayList<>(List.of(
            "/auth/login",
            "/error",
            "/",
            "/*.html",
            "/app.css",
            "/css/**",
            "/js/**",
            "/images/**",
            "/favicon.ico"
    ));
}
