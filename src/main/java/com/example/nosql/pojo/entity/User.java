package com.example.nosql.pojo.entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 用户实体，对应 `user` 表。
 * password 存的是 PasswordUtil.encode 生成的 salt$hash，不是明文。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class User {

    private Long userId;
    private String phone;
    private String password;
    private String nickname;
    private Integer status;
    private LocalDateTime createdAt;
}
