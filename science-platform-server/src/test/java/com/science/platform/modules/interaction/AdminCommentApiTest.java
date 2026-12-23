package com.science.platform.modules.interaction;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.science.platform.modules.interaction.mapper.InteractionCommentMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 后台评论管理（第三轮修复 G1）。
 *
 * <p>覆盖四件事：管理员能跨内容检索、评审员无权进入、删除为逻辑删除且前台立刻不可见、
 * 非法目标类型被拒绝。类级 {@code @Transactional} 保证测试产生的评论与删除都回滚。</p>
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AdminCommentApiTest {

    /** 演示数据里的已发布文章 */
    private static final long ARTICLE_ID = 4L;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private InteractionCommentMapper commentMapper;

    private JsonNode readJson(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    private String token(String username) throws Exception {
        String payload = objectMapper.writeValueAsString(Map.of("username", username, "password", "123456"));
        MvcResult result = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isOk())
                .andReturn();
        return readJson(result).path("data").path("token").asText();
    }

    /** 用指定用户在某篇文章下发一条评论，返回评论 ID */
    private long createComment(String token, String content) throws Exception {
        String body = objectMapper.writeValueAsString(Map.of(
                "targetType", "ARTICLE",
                "targetId", ARTICLE_ID,
                "content", content));
        MvcResult result = mockMvc.perform(post("/api/v1/comments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        return readJson(result).path("data").path("id").asLong();
    }

    @Test
    @DisplayName("管理员可按关键词检索评论，并带回目标标题与评论者")
    void adminCanListAndSearch() throws Exception {
        String userToken = token("user01");
        String adminToken = token("admin01");
        String marker = "后台检索唯一标记-" + System.nanoTime();
        long commentId = createComment(userToken, marker);

        MvcResult result = mockMvc.perform(get("/api/v1/admin/comments")
                        .param("keyword", marker)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andReturn();

        JsonNode row = readJson(result).path("data").path("records").get(0);
        assertEquals(commentId, row.path("id").asLong());
        assertEquals("ARTICLE", row.path("targetType").asText());
        assertTrue(row.path("targetTitle").asText().length() > 0, "后台列表应带回目标标题");
        assertNotNull(row.path("userName").asText());
        assertEquals("VISIBLE", row.path("status").asText());
    }

    @Test
    @DisplayName("评审员无权访问后台评论接口")
    void reviewerCannotAccess() throws Exception {
        mockMvc.perform(get("/api/v1/admin/comments")
                        .header("Authorization", "Bearer " + token("reviewer01")))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("管理员删除后：前台不再可见，后台仍可按已删除筛出")
    void adminDeleteHidesFromPublicButKeepsRecord() throws Exception {
        String userToken = token("user01");
        String adminToken = token("admin01");
        String marker = "待删除评论-" + System.nanoTime();
        long commentId = createComment(userToken, marker);

        mockMvc.perform(delete("/api/v1/admin/comments/" + commentId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());

        assertEquals("DELETED", commentMapper.selectById(commentId).getStatus(), "应为逻辑删除");

        // 前台按目标查评论，已删除的不再出现
        MvcResult publicResult = mockMvc.perform(get("/api/v1/comments")
                        .param("targetType", "ARTICLE")
                        .param("targetId", String.valueOf(ARTICLE_ID))
                        .param("size", "100"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode records = readJson(publicResult).path("data").path("records");
        boolean visible = false;
        for (JsonNode record : records) {
            if (record.path("id").asLong() == commentId) {
                visible = true;
                break;
            }
        }
        assertTrue(!visible, "已删除评论不应出现在前台列表");

        // 后台按 DELETED 仍能查到，便于追溯
        MvcResult adminResult = mockMvc.perform(get("/api/v1/admin/comments")
                        .param("status", "DELETED")
                        .param("keyword", marker)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn();
        assertEquals(1, readJson(adminResult).path("data").path("total").asInt());
    }

    @Test
    @DisplayName("不支持的目标类型返回 400")
    void rejectsUnknownTargetType() throws Exception {
        mockMvc.perform(get("/api/v1/admin/comments")
                        .param("targetType", "TOPIC")
                        .header("Authorization", "Bearer " + token("admin01")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(
                        org.hamcrest.Matchers.containsString("不支持的目标类型")));
    }

    @Test
    @DisplayName("管理员可隐藏正常评论并恢复显示，非管理员无权操作，非法状态流转返回 400")
    void adminHideAndRestoreCommentLifecycle() throws Exception {
        String userToken = token("user01");
        String reviewerToken = token("reviewer01");
        String adminToken = token("admin01");
        String marker = "隐藏与恢复测试-" + System.nanoTime();
        long commentId = createComment(userToken, marker);

        // 评审员无权隐藏 -> 403
        mockMvc.perform(post("/api/v1/admin/comments/" + commentId + "/hide")
                        .header("Authorization", "Bearer " + reviewerToken))
                .andExpect(status().isForbidden());

        // 正常状态不能直接恢复显示 -> 400
        mockMvc.perform(post("/api/v1/admin/comments/" + commentId + "/restore")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("只有已隐藏的评论可以恢复显示"));

        // 管理员隐藏评论 -> HIDDEN，前台不可见，后台 HIDDEN 筛选可见
        mockMvc.perform(post("/api/v1/admin/comments/" + commentId + "/hide")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
        assertEquals("HIDDEN", commentMapper.selectById(commentId).getStatus());

        MvcResult publicAfterHide = mockMvc.perform(get("/api/v1/comments")
                        .param("targetType", "ARTICLE")
                        .param("targetId", String.valueOf(ARTICLE_ID))
                        .param("size", "100"))
                .andExpect(status().isOk())
                .andReturn();
        boolean visibleAfterHide = false;
        for (JsonNode record : readJson(publicAfterHide).path("data").path("records")) {
            if (record.path("id").asLong() == commentId) {
                visibleAfterHide = true;
                break;
            }
        }
        assertTrue(!visibleAfterHide, "隐藏后的评论不应出现在前台列表");

        // 已隐藏再次隐藏 -> 400
        mockMvc.perform(post("/api/v1/admin/comments/" + commentId + "/hide")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("只有正常状态的评论可以隐藏"));

        // 管理员恢复显示 -> VISIBLE，前台重新可见
        mockMvc.perform(post("/api/v1/admin/comments/" + commentId + "/restore")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
        assertEquals("VISIBLE", commentMapper.selectById(commentId).getStatus());

        MvcResult publicAfterRestore = mockMvc.perform(get("/api/v1/comments")
                        .param("targetType", "ARTICLE")
                        .param("targetId", String.valueOf(ARTICLE_ID))
                        .param("size", "100"))
                .andExpect(status().isOk())
                .andReturn();
        boolean visibleAfterRestore = false;
        for (JsonNode record : readJson(publicAfterRestore).path("data").path("records")) {
            if (record.path("id").asLong() == commentId) {
                visibleAfterRestore = true;
                break;
            }
        }
        assertTrue(visibleAfterRestore, "恢复显示后的评论应重新出现在前台列表");
    }

    @Test
    @DisplayName("管理员支持按评论者筛选、批量隐藏与批量删除，并向被治理评论作者发送站内通知")
    void adminFilterByAuthorBatchOpsAndNotifications() throws Exception {
        String userToken = token("user01");
        String adminToken = token("admin01");
        String prefix = "批量治理测试-" + System.nanoTime();
        long c1 = createComment(userToken, prefix + "-1");
        long c2 = createComment(userToken, prefix + "-2");

        // 按评论者关键词（user01 / 好奇的小周）精准筛选
        MvcResult byAuthor = mockMvc.perform(get("/api/v1/admin/comments")
                        .param("keyword", prefix)
                        .param("authorKeyword", "好奇的小周")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn();
        assertEquals(2, readJson(byAuthor).path("data").path("total").asInt());

        // 批量隐藏两条正常评论
        String idsBody = objectMapper.writeValueAsString(Map.of("ids", java.util.List.of(c1, c2)));
        mockMvc.perform(post("/api/v1/admin/comments/batch-hide")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(idsBody)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.affected").value(2));
        assertEquals("HIDDEN", commentMapper.selectById(c1).getStatus());
        assertEquals("HIDDEN", commentMapper.selectById(c2).getStatus());

        // 批量删除两条已隐藏评论
        mockMvc.perform(post("/api/v1/admin/comments/batch-delete")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(idsBody)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.affected").value(2));
        assertEquals("DELETED", commentMapper.selectById(c1).getStatus());
        assertEquals("DELETED", commentMapper.selectById(c2).getStatus());

        // 校验评论作者收到隐藏与删除站内通知
        MvcResult notices = mockMvc.perform(get("/api/v1/notifications")
                        .param("size", "20")
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isOk())
                .andReturn();
        boolean foundHideNotice = false;
        boolean foundDeleteNotice = false;
        for (JsonNode n : readJson(notices).path("data").path("records")) {
            if ("SYSTEM".equals(n.path("type").asText())) {
                if ("评论已被隐藏".equals(n.path("title").asText())) foundHideNotice = true;
                if ("评论已被删除".equals(n.path("title").asText())) foundDeleteNotice = true;
            }
        }
        assertTrue(foundHideNotice, "隐藏评论应向作者发送站内通知");
        assertTrue(foundDeleteNotice, "删除评论应向作者发送站内通知");
    }
}
