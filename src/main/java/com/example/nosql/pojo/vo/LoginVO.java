package com.example.nosql.pojo.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 登录成功返回：token 由前端保存，后续请求带 Authorization: Bearer {token}。
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class LoginVO {

    private String token;
    private Long userId;
    private String nickname;
    private Long expireSeconds;
}
