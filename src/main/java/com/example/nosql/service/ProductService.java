package com.example.nosql.service;

import com.example.nosql.common.BusinessException;
import com.example.nosql.common.PageResult;
import com.example.nosql.mapper.InventoryMapper;
import com.example.nosql.mapper.ProductMapper;
import com.example.nosql.pojo.dto.ProductSaveRequest;
import com.example.nosql.pojo.entity.Inventory;
import com.example.nosql.pojo.entity.Product;
import com.example.nosql.pojo.entity.ProductDetail;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 商品增删改查。
 * 读走 CacheService；写先落 MySQL，成功后删缓存。
 */
@Service
public class ProductService {

    private final ProductMapper productMapper;
    private final InventoryMapper inventoryMapper;
    private final CacheService cacheService;

    public ProductService(ProductMapper productMapper,
                          InventoryMapper inventoryMapper,
                          CacheService cacheService) {
        this.productMapper = productMapper;
        this.inventoryMapper = inventoryMapper;
        this.cacheService = cacheService;
    }

    public ProductDetail getById(Long productId) {
        return cacheService.getProductDetail(productId);
    }

    public PageResult<ProductDetail> list(Integer page, Integer size) {
        int currentPage = page == null ? 1 : page;
        int pageSize = size == null ? 10 : size;
        if (currentPage < 1) {
            throw new BusinessException(400, "页码必须大于 0");
        }
        if (pageSize < 1 || pageSize > 100) {
            throw new BusinessException(400, "每页数量必须在 1~100 之间");
        }
        long total = productMapper.countAll();
        List<ProductDetail> list = productMapper.selectDetailPage((currentPage - 1) * pageSize, pageSize);
        // 列表是后台分页查询，直接读库，不走热点缓存
        list.forEach(item -> item.setSource("mysql"));
        return new PageResult<>(total, currentPage, pageSize, list);
    }

    @Transactional(rollbackFor = Exception.class)
    public Long create(ProductSaveRequest request) {
        validateCreate(request);

        Product product = Product.builder()
                .productName(request.getProductName().trim())
                .price(request.getPrice())
                .status(request.getStatus() == null ? 1 : request.getStatus())
                .createdAt(LocalDateTime.now())
                .build();
        productMapper.insert(product);

        Inventory inventory = Inventory.builder()
                .productId(product.getProductId())
                .stockQty(request.getStockQty() == null ? 0 : request.getStockQty())
                .build();
        inventoryMapper.insert(inventory);

        // 新增不预写缓存，等第一次读时回填；这里删一下只是防止旧 key 意外存在
        cacheService.evictProduct(product.getProductId());
        return product.getProductId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void update(Long productId, ProductSaveRequest request) {
        if (productId == null) {
            throw new BusinessException(400, "商品ID不能为空");
        }
        if (request == null) {
            throw new BusinessException(400, "请求体不能为空");
        }
        Product existing = productMapper.selectById(productId);
        if (existing == null) {
            throw new BusinessException(404, "商品不存在");
        }
        if (request.getProductName() != null && request.getProductName().trim().isEmpty()) {
            throw new BusinessException(400, "商品名称不能为空");
        }
        if (request.getPrice() != null && request.getPrice().signum() < 0) {
            throw new BusinessException(400, "价格不能为负数");
        }
        if (request.getStockQty() != null && request.getStockQty() < 0) {
            throw new BusinessException(400, "库存不能为负数");
        }

        boolean hasProductFields = request.getProductName() != null
                || request.getPrice() != null
                || request.getStatus() != null;
        if (hasProductFields) {
            Product update = Product.builder()
                    .productId(productId)
                    .productName(request.getProductName() == null ? null : request.getProductName().trim())
                    .price(request.getPrice())
                    .status(request.getStatus())
                    .build();
            productMapper.updateById(update);
        }

        // 后台改库存直接覆盖；秒杀扣库存走 StockService 的锁流程
        if (request.getStockQty() != null) {
            inventoryMapper.updateStock(productId, request.getStockQty());
        }

        // 先更新 MySQL，成功后删缓存；不做延迟双删，旧值最多活到 TTL 到期
        cacheService.evictProduct(productId);
    }

    @Transactional(rollbackFor = Exception.class)
    public void delete(Long productId) {
        int rows = productMapper.deleteById(productId);
        if (rows == 0) {
            throw new BusinessException(404, "商品不存在");
        }
        // inventory 由外键 ON DELETE CASCADE 一并删除
        cacheService.evictProduct(productId);
    }

    private void validateCreate(ProductSaveRequest request) {
        if (request == null) {
            throw new BusinessException(400, "请求体不能为空");
        }
        if (request.getProductName() == null || request.getProductName().trim().isEmpty()) {
            throw new BusinessException(400, "商品名称不能为空");
        }
        if (request.getPrice() == null || request.getPrice().signum() < 0) {
            throw new BusinessException(400, "价格不能为空且不能为负数");
        }
        if (request.getStockQty() != null && request.getStockQty() < 0) {
            throw new BusinessException(400, "库存不能为负数");
        }
    }
}
