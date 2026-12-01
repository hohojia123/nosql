package com.example.nosql.pojo.entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 商品 + 库存联查结果，也是场景 3 写进 Redis 的缓存对象。
 * source 不是数据库字段，只用来在响应里标出本次数据来自 redis 还是 mysql。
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

    /** 数据来源：redis / mysql；写缓存前会被置空，避免缓存里固化来源 */
    private String source;

    public ProductDetail copyWithoutSource() {
        return ProductDetail.builder()
                .productId(productId)
                .productName(productName)
                .price(price)
                .status(status)
                .createdAt(createdAt)
                .stockQty(stockQty)
                .source(null)
                .build();
    }
}
