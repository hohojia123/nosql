package com.example.nosql.util;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.HexFormat;

/**
 * 密码工具：SHA-256 加盐，不引入额外依赖。
 * 存储格式：salt$hash，salt 为 16 位十六进制（8 字节随机数）。
 */
public final class PasswordUtil {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String SEPARATOR = "$";

    private PasswordUtil() {
    }

    /** 生成 salt$hash */
    public static String encode(String rawPassword) {
        byte[] saltBytes = new byte[8];
        RANDOM.nextBytes(saltBytes);
        String salt = HexFormat.of().formatHex(saltBytes);
        return salt + SEPARATOR + sha256Hex(salt + rawPassword);
    }

    /** 校验明文密码与数据库中的 salt$hash 是否匹配 */
    public static boolean matches(String rawPassword, String stored) {
        if (rawPassword == null || stored == null) {
            return false;
        }
        int index = stored.indexOf(SEPARATOR);
        if (index <= 0 || index == stored.length() - 1) {
            return false;
        }
        String salt = stored.substring(0, index);
        String expected = stored.substring(index + 1);
        String actual = sha256Hex(salt + rawPassword);
        // 定长比较，避免时间侧信道
        return MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8),
                actual.getBytes(StandardCharsets.UTF_8));
    }

    private static String sha256Hex(String text) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(text.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("当前 JDK 不支持 SHA-256", e);
        }
    }
}
