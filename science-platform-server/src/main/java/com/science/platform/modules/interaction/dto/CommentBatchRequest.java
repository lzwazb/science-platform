package com.science.platform.modules.interaction.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/**
 * 后台评论批量治理请求（批量隐藏 / 批量删除）。
 */
@Data
public class CommentBatchRequest {

    @NotEmpty(message = "请至少选择一条评论")
    @Size(max = 50, message = "单次批量操作最多 50 条评论")
    private List<@NotNull(message = "评论 ID 不能为空") Long> ids;
}
