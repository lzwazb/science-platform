package com.science.platform.modules.system;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.science.platform.common.exception.BusinessException;
import com.science.platform.modules.notification.service.NotificationService;
import com.science.platform.modules.system.service.OperationLogService;
import com.science.platform.modules.work.entity.CreatorWork;
import com.science.platform.modules.work.mapper.CreatorWorkMapper;
import com.science.platform.modules.work.service.WorkQueryService;
import com.science.platform.modules.work.service.WorkReviewService;
import com.science.platform.modules.work.service.WorkService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Wave 1（A1/A2/A3/B1）安全与业务闭环集成测试。
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class Wave1SecurityAndFlowApiTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    private String loginAndGetToken(String username, String password) throws Exception {
        String payload = objectMapper.writeValueAsString(Map.of("username", username, "password", password));
        MvcResult result = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode root = objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
        return root.path("data").path("token").asText();
    }

    // ---------- A1: 修改密码 & 超管重置密码 ----------

    @Test
    @DisplayName("A1 用户修改密码：校验原密码、禁新旧相同、修改后新密码可登录")
    void changeOwnPasswordFlow() throws Exception {
        String userToken = loginAndGetToken("user01", "123456");

        // 原密码错误 -> 400
        mockMvc.perform(put("/api/v1/users/me/password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "oldPassword", "wrongpass",
                                "newPassword", "newpass123")))
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("原密码不正确"));

        // 新旧密码相同 -> 400
        mockMvc.perform(put("/api/v1/users/me/password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "oldPassword", "123456",
                                "newPassword", "123456")))
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("新密码不能与原密码相同"));

        // 正常修改 -> 200
        mockMvc.perform(put("/api/v1/users/me/password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "oldPassword", "123456",
                                "newPassword", "newpass123")))
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isOk());

        // 旧密码登录失败，新密码登录成功
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", "user01",
                                "password", "123456"))))
                .andExpect(status().isUnauthorized());

        loginAndGetToken("user01", "newpass123");
    }

    @Test
    @DisplayName("A1 仅超级管理员可重置密码，留空重置为 123456 并记入操作审计日志")
    void superAdminResetPasswordAndPermissionBoundary() throws Exception {
        String adminToken = loginAndGetToken("admin01", "123456");
        String superToken = loginAndGetToken("superadmin", "123456");

        // 普通管理员无权重置密码 -> 403
        mockMvc.perform(post("/api/v1/admin/users/6/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isForbidden());

        // 超管重置为自定义密码
        mockMvc.perform(post("/api/v1/admin/users/6/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"newPassword\":\"reset888\"}")
                        .header("Authorization", "Bearer " + superToken))
                .andExpect(status().isOk());
        loginAndGetToken("user01", "reset888");

        // 超管留空重置为默认 123456
        mockMvc.perform(post("/api/v1/admin/users/6/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}")
                        .header("Authorization", "Bearer " + superToken))
                .andExpect(status().isOk());
        loginAndGetToken("user01", "123456");

        // 审计日志存在 USER_RESET_PASSWORD 记录
        MvcResult logRes = mockMvc.perform(get("/api/v1/admin/operation-logs")
                        .param("module", "USER")
                        .param("action", "USER_RESET_PASSWORD")
                        .header("Authorization", "Bearer " + superToken))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode records = objectMapper.readTree(
                logRes.getResponse().getContentAsString(StandardCharsets.UTF_8)).path("data").path("records");
        assertTrue(records.size() >= 1, "重置密码应写入 USER_RESET_PASSWORD 操作日志");
    }

    // ---------- A2: 反馈目标存在性校验 & 安全图片 URL 校验 ----------

    @Test
    @DisplayName("A2 反馈目标不存在时返回 404，拒绝写入孤儿反馈；且拒绝已下线的 WRONG_CONTENT 类型")
    void feedbackRejectsNonExistentTarget() throws Exception {
        String userToken = loginAndGetToken("user01", "123456");

        // 正文纠错已归属「提交纠错/补充」，内容反馈接口不再接受 WRONG_CONTENT
        mockMvc.perform(post("/api/v1/feedback")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "targetType", "ARTICLE",
                                "targetId", 1L,
                                "feedbackType", "WRONG_CONTENT",
                                "description", "测试旧反馈类型拦截")))
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/v1/feedback")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "targetType", "ARTICLE",
                                "targetId", 999999L,
                                "feedbackType", "SUGGESTION",
                                "description", "不存在的文章")))
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(404));
    }

    @Test
    @DisplayName("A2 头像与封面 URL 拦截非法值，放行安全路径与空串")
    void safeImageUrlValidation() throws Exception {
        String userToken = loginAndGetToken("user01", "123456");

        // 非法头像 URL -> 400
        for (String bad : new String[]{"123", "javascript:alert(1)", "/uploads/../secret.png", "data:image/png;base64,abc"}) {
            mockMvc.perform(put("/api/v1/users/me")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of("avatar", bad)))
                            .header("Authorization", "Bearer " + userToken))
                    .andExpect(status().isBadRequest());
        }

        // 合法头像 URL -> 200
        for (String good : new String[]{"/uploads/202612/a.png", "/images/articles/a.jpg", "https://example.com/a.webp", ""}) {
            mockMvc.perform(put("/api/v1/users/me")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of("avatar", good)))
                            .header("Authorization", "Bearer " + userToken))
                    .andExpect(status().isOk());
        }

        // 作品非法封面 -> 400
        mockMvc.perform(post("/api/v1/creator/works")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", "非法封面测试",
                                "content", "内容",
                                "categoryId", 7,
                                "coverUrl", "123")))
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isBadRequest());
    }

    // ---------- A3: 作品审核并发 CAS 409 ----------

    @Test
    @DisplayName("A3 作品审核并发冲突（CAS affected=0）抛 409 且不发送通知")
    void workReviewCasConflictThrows409() {
        CreatorWorkMapper workMapper = Mockito.mock(CreatorWorkMapper.class);
        WorkQueryService queryService = Mockito.mock(WorkQueryService.class);
        NotificationService notificationService = Mockito.mock(NotificationService.class);
        OperationLogService operationLogService = Mockito.mock(OperationLogService.class);

        CreatorWork pendingWork = new CreatorWork();
        pendingWork.setId(99L);
        pendingWork.setCreatorId(4L);
        pendingWork.setTitle("并发测试作品");
        pendingWork.setStatus(WorkService.STATUS_PENDING);

        when(workMapper.selectById(99L)).thenReturn(pendingWork);
        when(workMapper.update(isNull(), any())).thenReturn(0);

        WorkReviewService service = new WorkReviewService(
                workMapper, queryService, notificationService, operationLogService);
        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.approve(99L, "通过", 3L));
        assertEquals(409, ex.getCode(), "并发状态变更应返回 409 Conflict");
        verify(notificationService, never()).send(any(), any(), any(), any(), any(), any());
    }

    // ---------- B1: 活动投稿撤回 ----------

    @Test
    @DisplayName("B1 活动投稿撤回：本人未评审可撤回，已评审与非本人均被拒绝")
    void withdrawEventSubmissionFlow() throws Exception {
        String creatorToken = loginAndGetToken("creator01", "123456");
        String userToken = loginAndGetToken("user01", "123456");

        // 非本人尝试撤回投稿 #2（creator01 的未评审投稿）-> 403
        mockMvc.perform(post("/api/v1/events/submissions/2/withdraw")
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isForbidden());

        // 本人尝试撤回已有评审记录的投稿 #1 -> 400
        mockMvc.perform(post("/api/v1/events/submissions/1/withdraw")
                        .header("Authorization", "Bearer " + creatorToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("该投稿已有评审记录，不能撤回"));

        // 本人撤回未评审投稿 #2 -> 200 且状态变为 WITHDRAWN
        mockMvc.perform(post("/api/v1/events/submissions/2/withdraw")
                        .header("Authorization", "Bearer " + creatorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("WITHDRAWN"));

        // 重复撤回 -> 400
        mockMvc.perform(post("/api/v1/events/submissions/2/withdraw")
                        .header("Authorization", "Bearer " + creatorToken))
                .andExpect(status().isBadRequest());
    }
}
