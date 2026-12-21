package com.science.platform.modules.system.vo;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 后台操作审计日志展示对象。
 */
@Data
public class OperationLogVO {

    private Long id;

    private Long operatorId;

    private String operatorUsername;

    private String operatorNickname;

    /** 所属业务模块（与 targetType 对齐，便于前端筛选展示） */
    private String module;

    /** 动作编码，如 CONTRIBUTION_APPROVE */
    private String action;

    private String targetType;

    private Long targetId;

    private String detail;

    private LocalDateTime createdAt;
}
