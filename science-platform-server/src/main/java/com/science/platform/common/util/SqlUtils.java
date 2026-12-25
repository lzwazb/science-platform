package com.science.platform.common.util;

/**
 * SQL 查询辅助工具。
 */
public final class SqlUtils {

    private SqlUtils() {
    }

    /**
     * 转义 LIKE 通配符，避免用户输入的 {@code %}、{@code _} 或 {@code \} 被当作通配符。
     */
    public static String escapeLike(String keyword) {
        if (keyword == null) {
            return null;
        }
        return keyword.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
