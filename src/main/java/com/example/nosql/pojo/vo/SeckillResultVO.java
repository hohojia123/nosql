package com.example.nosql.pojo.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 秒杀结果；mode 为 locked / unlocked，方便演示时对比。
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class SeckillResultVO {

    private Long productId;
    private Integer qty;
    private Integer remaining;
    private String mode;
}
