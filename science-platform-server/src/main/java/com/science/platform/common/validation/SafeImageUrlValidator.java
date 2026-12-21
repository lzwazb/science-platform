package com.science.platform.common.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

import java.util.Locale;

/**
 * {@link SafeImageUrl} 校验器实现。
 */
public class SafeImageUrlValidator implements ConstraintValidator<SafeImageUrl, String> {

    @Override
    public boolean isValid(String value, ConstraintValidatorContext context) {
        if (value == null) {
            return true;
        }
        String trimmed = value.trim();
        if (trimmed.isEmpty()) {
            return true;
        }
        // 禁止包含空白字符或路径穿越片段
        for (int i = 0; i < trimmed.length(); i++) {
            if (Character.isWhitespace(trimmed.charAt(i))) {
                return false;
            }
        }
        if (trimmed.contains("..")) {
            return false;
        }

        String lower = trimmed.toLowerCase(Locale.ROOT);
        if (lower.startsWith("javascript:") || lower.startsWith("data:") || lower.startsWith("vbscript:")) {
            return false;
        }
        if (lower.startsWith("/uploads/") && trimmed.length() > "/uploads/".length()) {
            return true;
        }
        if (lower.startsWith("/images/") && trimmed.length() > "/images/".length()) {
            return true;
        }
        if (lower.startsWith("http://") && trimmed.length() > "http://".length()) {
            return true;
        }
        if (lower.startsWith("https://") && trimmed.length() > "https://".length()) {
            return true;
        }
        return false;
    }
}
