package com.example.nosql.pojo.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 缓存命中率统计。
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class CacheStatsVO {

    private Long hit;
    private Long miss;
    private Double hitRate;
}
