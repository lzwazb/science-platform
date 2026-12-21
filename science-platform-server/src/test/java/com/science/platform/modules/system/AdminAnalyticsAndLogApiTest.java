package com.science.platform.modules.system;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 后台操作审计日志与仪表盘图表统计接口测试。
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AdminAnalyticsAndLogApiTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    private String token(String username) throws Exception {
        String payload = objectMapper.writeValueAsString(Map.of("username", username, "password", "123456"));
        MvcResult result = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode root = objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
        return root.path("data").path("token").asText();
    }

    @Test
    @DisplayName("普通用户与评审员无权访问审计日志与图表统计接口（403）")
    void userAndReviewerForbidden() throws Exception {
        String userToken = token("user01");
        String reviewerToken = token("reviewer01");

        mockMvc.perform(get("/api/v1/admin/operation-logs")
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/admin/dashboard/charts")
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/admin/operation-logs")
                        .header("Authorization", "Bearer " + reviewerToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/admin/dashboard/charts")
                        .header("Authorization", "Bearer " + reviewerToken))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("管理员与超管可分页查询并筛选操作审计日志")
    void adminAndSuperAdminCanQueryOperationLogs() throws Exception {
        String adminToken = token("admin01");
        String superToken = token("superadmin");

        MvcResult listRes = mockMvc.perform(get("/api/v1/admin/operation-logs")
                        .param("page", "1")
                        .param("size", "5")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.pageNum").value(1))
                .andExpect(jsonPath("$.data.pageSize").value(5))
                .andReturn();

        JsonNode data = objectMapper.readTree(
                listRes.getResponse().getContentAsString(StandardCharsets.UTF_8)).path("data");
        assertTrue(data.path("total").asLong() >= 1, "演示数据中应存在操作审计日志");
        JsonNode first = data.path("records").get(0);
        assertFalse(first.path("action").asText().isEmpty());
        assertFalse(first.path("operatorUsername").asText().isEmpty());
        assertFalse(first.path("operatorNickname").asText().isEmpty());

        // 按 module 与 action 筛选
        MvcResult filtered = mockMvc.perform(get("/api/v1/admin/operation-logs")
                        .param("module", "CONTRIBUTION")
                        .param("action", "CONTRIBUTION_APPROVE")
                        .header("Authorization", "Bearer " + superToken))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode filteredRecords = objectMapper.readTree(
                filtered.getResponse().getContentAsString(StandardCharsets.UTF_8)).path("data").path("records");
        assertTrue(filteredRecords.size() >= 1);
        filteredRecords.forEach(node -> {
            assertEquals("CONTRIBUTION", node.path("module").asText());
            assertEquals("CONTRIBUTION_APPROVE", node.path("action").asText());
        });

        // 按操作人昵称/用户名关键词搜索
        MvcResult kwRes = mockMvc.perform(get("/api/v1/admin/operation-logs")
                        .param("keyword", "reviewer01")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode kwRecords = objectMapper.readTree(
                kwRes.getResponse().getContentAsString(StandardCharsets.UTF_8)).path("data").path("records");
        assertTrue(kwRecords.size() >= 1);
        kwRecords.forEach(node -> assertEquals("reviewer01", node.path("operatorUsername").asText()));
    }

    @Test
    @DisplayName("管理员与超管可获取仪表盘图表统计且结构完整")
    void adminAndSuperAdminCanGetDashboardCharts() throws Exception {
        String adminToken = token("admin01");
        String superToken = token("superadmin");

        MvcResult res = mockMvc.perform(get("/api/v1/admin/dashboard/charts")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.categoryDistribution").isArray())
                .andExpect(jsonPath("$.data.reviewStatusBreakdown.contributions.pending").isNumber())
                .andExpect(jsonPath("$.data.reviewStatusBreakdown.contributions.approved").isNumber())
                .andExpect(jsonPath("$.data.reviewStatusBreakdown.contributions.rejected").isNumber())
                .andExpect(jsonPath("$.data.reviewStatusBreakdown.contributions.withdrawn").isNumber())
                .andExpect(jsonPath("$.data.reviewStatusBreakdown.works.draft").isNumber())
                .andExpect(jsonPath("$.data.reviewStatusBreakdown.works.pending").isNumber())
                .andExpect(jsonPath("$.data.reviewStatusBreakdown.works.approved").isNumber())
                .andExpect(jsonPath("$.data.reviewStatusBreakdown.works.rejected").isNumber())
                .andExpect(jsonPath("$.data.reviewStatusBreakdown.works.offline").isNumber())
                .andExpect(jsonPath("$.data.recentTrends.length()").value(14))
                .andReturn();

        JsonNode data = objectMapper.readTree(
                res.getResponse().getContentAsString(StandardCharsets.UTF_8)).path("data");
        assertTrue(data.path("categoryDistribution").size() >= 1, "应返回启用的科普分类分布");
        assertTrue(data.path("reviewStatusBreakdown").path("works").path("approved").asLong() >= 1);
        assertTrue(data.path("recentTrends").get(0).path("date").asText().matches("^\\d{2}-\\d{2}$"));

        mockMvc.perform(get("/api/v1/admin/dashboard/charts")
                        .header("Authorization", "Bearer " + superToken))
                .andExpect(status().isOk());
    }
}
