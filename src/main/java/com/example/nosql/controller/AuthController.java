package com.example.nosql.controller;

import com.example.nosql.common.Result;
import com.example.nosql.pojo.dto.LoginRequest;
import com.example.nosql.pojo.vo.LoginVO;
import com.example.nosql.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 场景 1：登录 / 退出 / 当前用户。
 * 只有 /auth/login 在拦截器白名单里，logout 和 me 必须带 token。
 */
@RestController
@RequestMapping("/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/login")
    public Result<LoginVO> login(@RequestBody(required = false) LoginRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("请求体不能为空");
        }
        return Result.success(authService.login(request.getPhone(), request.getPassword()));
    }

    @PostMapping("/logout")
    public Result<Void> logout(HttpServletRequest request) {
        Object userId = request.getAttribute("userId");
        Object token = request.getAttribute("token");
        authService.logout(token == null ? null : String.valueOf(token),
                userId == null ? null : Long.valueOf(String.valueOf(userId)));
        return Result.success();
    }

    @GetMapping("/me")
    public Result<Map<String, Object>> me(HttpServletRequest request) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("userId", request.getAttribute("userId"));
        data.put("phone", request.getAttribute("phone"));
        return Result.success(data);
    }
}
