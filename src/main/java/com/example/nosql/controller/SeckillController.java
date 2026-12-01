package com.example.nosql.controller;

import com.example.nosql.common.Result;
import com.example.nosql.pojo.vo.SeckillResultVO;
import com.example.nosql.service.StockService;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 场景 2：秒杀扣库存。
 */
@RestController
@RequestMapping("/seckill")
public class SeckillController {

    private final StockService stockService;

    public SeckillController(StockService stockService) {
        this.stockService = stockService;
    }

    @PostMapping("/{productId}")
    public Result<SeckillResultVO> seckill(@PathVariable Long productId,
                                           @RequestParam(defaultValue = "1") Integer qty) {
        return Result.success(stockService.seckill(productId, qty));
    }
}
