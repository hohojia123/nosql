package com.example.nosql.pojo.entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 商品 + 库存联查结果，也是场景 3 写进 Redis 的缓存对象。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProductDetail {

    private Long productId;
    private String productName;
    private BigDecimal price;
    private Integer status;
    private LocalDateTime createdAt;
    private Integer stockQty;
}
