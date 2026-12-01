package com.example.nosql.pojo.dto;

import lombok.Data;

import java.math.BigDecimal;

/**
 * 商品新增 / 修改请求体。
 * 新增时 productName、price 必填；修改时按非 null 字段更新。
 */
@Data
public class ProductSaveRequest {

    private String productName;
    private BigDecimal price;
    private Integer status;
    private Integer stockQty;
}
