package com.example.nosql.pojo.entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 库存实体，对应 inventory 表；与 product 是 1-1。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Inventory {

    private Long productId;
    private Integer stockQty;
}
