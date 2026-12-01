package com.example.nosql.controller;

import com.example.nosql.common.PageResult;
import com.example.nosql.common.Result;
import com.example.nosql.pojo.dto.ProductSaveRequest;
import com.example.nosql.pojo.entity.ProductDetail;
import com.example.nosql.service.ProductService;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 场景 3：商品 CRUD。
 * GET /products/{id} 是缓存演示入口（响应里的 source 字段会标 mysql / redis）。
 */
@RestController
@RequestMapping("/products")
public class ProductController {

    private final ProductService productService;

    public ProductController(ProductService productService) {
        this.productService = productService;
    }

    @GetMapping
    public Result<PageResult<ProductDetail>> list(
            @RequestParam(defaultValue = "1") Integer page,
            @RequestParam(defaultValue = "10") Integer size) {
        return Result.success(productService.list(page, size));
    }

    @GetMapping("/{productId}")
    public Result<ProductDetail> detail(@PathVariable Long productId) {
        return Result.success(productService.getById(productId));
    }

    @PostMapping
    public Result<Long> create(@RequestBody ProductSaveRequest request) {
        return Result.success(productService.create(request));
    }

    @PutMapping("/{productId}")
    public Result<Void> update(@PathVariable Long productId,
                               @RequestBody ProductSaveRequest request) {
        productService.update(productId, request);
        return Result.success();
    }

    @DeleteMapping("/{productId}")
    public Result<Void> delete(@PathVariable Long productId) {
        productService.delete(productId);
        return Result.success();
    }
}
