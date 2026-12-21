package com.science.platform.modules.user.dto;

import lombok.Data;

/**
 * 超级管理员重置用户密码请求（newPassword 可为空，留空时重置为默认密码 123456）。
 */
@Data
public class ResetPasswordRequest {

    private String newPassword;
}
