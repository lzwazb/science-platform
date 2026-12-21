package com.science.platform.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * 本地文件上传目录配置（对应 {@code app.upload.*}）。
 */
@Data
@Component
@ConfigurationProperties(prefix = "app.upload")
public class UploadProperties {

    /** 上传根目录，默认当前工作目录下的 ./uploads */
    private String dir = "./uploads";

    /** 解析为规范化后的绝对路径 */
    public Path resolveBaseDir() {
        return Paths.get(dir).toAbsolutePath().normalize();
    }
}
