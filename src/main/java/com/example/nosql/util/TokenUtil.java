package com.example.nosql.util;

import java.util.UUID;

/**
 * token 生成：UUID 去掉横线，32 位十六进制字符串。
 */
public final class TokenUtil {

    private TokenUtil() {
    }

    public static String generate() {
        return UUID.randomUUID().toString().replace("-", "");
    }
}
