package com.science.platform.modules.file;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.science.platform.config.UploadProperties;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 本地图片上传与静态资源映射测试。
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class FileUploadApiTest {

    /** 合法 1x1 透明 PNG 文件字节（含标准 PNG Magic Bytes） */
    private static final byte[] VALID_PNG_BYTES = new byte[]{
            (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
            0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52,
            0x00, 0x00, 0x00, 0x01, 0x00, 0x00, 0x00, 0x01,
            0x08, 0x06, 0x00, 0x00, 0x00, 0x1F, 0x15, (byte) 0xC4,
            (byte) 0x89, 0x00, 0x00, 0x00, 0x0A, 0x49, 0x44, 0x41,
            0x54, 0x78, (byte) 0x9C, 0x63, 0x00, 0x01, 0x00, 0x00,
            0x05, 0x00, 0x01, 0x0D, 0x0A, 0x2D, (byte) 0xB4, 0x00,
            0x00, 0x00, 0x00, 0x49, 0x45, 0x4E, 0x44, (byte) 0xAE,
            0x42, 0x60, (byte) 0x82
    };

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UploadProperties uploadProperties;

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
    @DisplayName("未登录上传图片返回 401")
    void anonymousUploadReturns401() throws Exception {
        MockMultipartFile file = new MockMultipartFile(
                "file", "sample.png", "image/png", VALID_PNG_BYTES);

        mockMvc.perform(multipart("/api/v1/files/upload").file(file))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401));
    }

    @Test
    @DisplayName("合法 PNG 上传返回 /uploads/... 且匿名 GET 可正常读取字节")
    void validPngUploadAndPublicStaticAccess() throws Exception {
        String userToken = token("user01");
        MockMultipartFile file = new MockMultipartFile(
                "file", "avatar.png", "image/png", VALID_PNG_BYTES);

        MvcResult uploadResult = mockMvc.perform(multipart("/api/v1/files/upload")
                        .file(file)
                        .param("scene", "avatar")
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.contentType").value("image/png"))
                .andExpect(jsonPath("$.data.size").value(VALID_PNG_BYTES.length))
                .andReturn();

        JsonNode data = objectMapper.readTree(
                uploadResult.getResponse().getContentAsString(StandardCharsets.UTF_8)).path("data");
        String url = data.path("url").asText();
        assertTrue(url.matches("^/uploads/\\d{6}/[a-f0-9]{32}\\.png$"),
                "返回的 URL 应符合 /uploads/{yyyyMM}/{uuid}.png 格式，实际：" + url);
        assertEquals(VALID_PNG_BYTES.length, data.path("size").asLong());

        String relativePath = url.substring("/uploads/".length());
        Path storedFile = uploadProperties.resolveBaseDir().resolve(relativePath).normalize();

        try {
            assertTrue(Files.exists(storedFile), "上传文件应已写入本地目录");

            // 静态资源 /uploads/** 对游客开放 GET
            MvcResult staticRes = mockMvc.perform(get(url))
                    .andExpect(status().isOk())
                    .andReturn();
            assertArrayEquals(VALID_PNG_BYTES, staticRes.getResponse().getContentAsByteArray(),
                    "GET /uploads/... 应返回与上传完全一致的图片字节");
        } finally {
            Files.deleteIfExists(storedFile);
        }
    }

    @Test
    @DisplayName("伪造扩展名（纯文本冒充 .png）被魔数校验 400 拒绝")
    void spoofedPngRejectedByMagicBytes() throws Exception {
        String userToken = token("user01");
        MockMultipartFile fakePng = new MockMultipartFile(
                "file",
                "evil.png",
                "image/png",
                "<script>alert(1)</script>".getBytes(StandardCharsets.UTF_8));

        mockMvc.perform(multipart("/api/v1/files/upload")
                        .file(fakePng)
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value(
                        org.hamcrest.Matchers.containsString("文件内容与图片格式不匹配")));
    }

    @Test
    @DisplayName("非法扩展名（.svg 与 .exe）被 400 拒绝")
    void disallowedExtensionsRejected() throws Exception {
        String userToken = token("user01");

        MockMultipartFile svg = new MockMultipartFile(
                "file",
                "icon.svg",
                "image/svg+xml",
                "<svg xmlns=\"http://www.w3.org/2000/svg\"></svg>".getBytes(StandardCharsets.UTF_8));
        mockMvc.perform(multipart("/api/v1/files/upload")
                        .file(svg)
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));

        MockMultipartFile exe = new MockMultipartFile(
                "file",
                "malware.exe",
                "application/octet-stream",
                new byte[]{0x4D, 0x5A, 0x00, 0x00});
        mockMvc.perform(multipart("/api/v1/files/upload")
                        .file(exe)
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));
    }
}
