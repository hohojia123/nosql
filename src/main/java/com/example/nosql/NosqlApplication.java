package com.example.nosql;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 课程作业 2：MySQL + Redis 电商演示。
 * 三种 Redis 场景：分布式 token、ZSET 分布式锁、Cache-Aside 热点缓存。
 */
@SpringBootApplication
public class NosqlApplication {

    public static void main(String[] args) {
        SpringApplication.run(NosqlApplication.class, args);
    }
}
