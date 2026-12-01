package com.example.nosql.mapper;

import com.example.nosql.pojo.entity.Product;
import com.example.nosql.pojo.entity.ProductDetail;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface ProductMapper {

    int insert(Product product);

    int updateById(Product product);

    int deleteById(@Param("productId") Long productId);

    Product selectById(@Param("productId") Long productId);

    /** 商品 + 库存联查，缓存回源用 */
    ProductDetail selectDetailById(@Param("productId") Long productId);

    /** 列表分页（手写 LIMIT，不引 PageHelper） */
    List<ProductDetail> selectDetailPage(@Param("offset") int offset, @Param("size") int size);

    long countAll();
}
