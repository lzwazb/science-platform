package com.science.platform.modules.file.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 图片上传返回结果。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class FileUploadVO {

    /** 可公开访问的相对 URL，如 /uploads/202612/xxxx.png */
    private String url;

    /** 存储后的安全文件名（UUID + 白名单扩展名） */
    private String filename;

    /** 文件大小（字节） */
    private long size;

    /** 规范化后的 MIME 类型 */
    private String contentType;
}
