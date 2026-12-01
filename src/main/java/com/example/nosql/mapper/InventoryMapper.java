package com.example.nosql.mapper;

import com.example.nosql.pojo.entity.Inventory;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface InventoryMapper {

    Inventory selectByProductId(@Param("productId") Long productId);

    Integer selectStock(@Param("productId") Long productId);

    int insert(Inventory inventory);

    /** 有锁场景：stock_qty >= qty 才扣，返回影响行数 */
    int decreaseStock(@Param("productId") Long productId, @Param("qty") Integer qty);

    /** 无锁对照场景：按读到的旧值覆盖写，暴露并发问题 */
    int updateStock(@Param("productId") Long productId, @Param("stockQty") Integer stockQty);
}
