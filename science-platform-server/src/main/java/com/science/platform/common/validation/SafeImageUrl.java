package com.science.platform.common.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 校验图片 URL 安全性：允许 null/空串，非空时只允许 /uploads/、/images/、http://、https://，
 * 拦截 javascript:、data:、路径穿越（..）及非法无协议字符串。
 */
@Documented
@Constraint(validatedBy = SafeImageUrlValidator.class)
@Target({ElementType.FIELD, ElementType.PARAMETER})
@Retention(RetentionPolicy.RUNTIME)
public @interface SafeImageUrl {

    String message() default "图片地址格式不合法，仅支持 /uploads/、/images/ 或 http(s):// 开头的安全链接";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
