package com.example.nosql.pojo.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 秒杀结果。
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class SeckillResultVO {

    private Long productId;
    private Integer qty;
    private Integer remaining;
}
