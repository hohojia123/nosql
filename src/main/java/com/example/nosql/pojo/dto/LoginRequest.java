package com.example.nosql.pojo.dto;

import lombok.Data;

/**
 * 登录请求体。
 */
@Data
public class LoginRequest {

    private String phone;
    private String password;
}
