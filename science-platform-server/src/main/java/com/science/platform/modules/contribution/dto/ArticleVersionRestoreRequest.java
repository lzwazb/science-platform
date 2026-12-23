package com.science.platform.modules.contribution.dto;

import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 管理员回滚文章历史版本请求。
 */
@Data
public class ArticleVersionRestoreRequest {

    @Size(max = 300, message = "回滚原因不能超过 300 个字符")
    private String reason;
}
