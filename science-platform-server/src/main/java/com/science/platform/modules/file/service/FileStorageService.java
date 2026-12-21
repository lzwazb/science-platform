package com.science.platform.modules.file.service;

import com.science.platform.common.exception.BusinessException;
import com.science.platform.config.UploadProperties;
import com.science.platform.modules.file.vo.FileUploadVO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 本地图片安全存储服务。
 *
 * <p>安全校验顺序：非空 -> 大小 ≤ 5MB -> 扩展名白名单 -> Content-Type 校验 ->
 * 文件魔数（Magic Bytes）校验 -> 规范化路径防穿越。显式拒绝 SVG/HTML/脚本等高风险文件。</p>
 */
@Service
public class FileStorageService {

    private static final Logger log = LoggerFactory.getLogger(FileStorageService.class);

    /** 单文件最大 5MB */
    public static final long MAX_FILE_SIZE = 5L * 1024 * 1024;

    private static final DateTimeFormatter MONTH_FORMAT = DateTimeFormatter.ofPattern("yyyyMM");

    /** 扩展名白名单 -> 规范化 MIME 类型 */
    private static final Map<String, String> ALLOWED_EXTENSIONS = Map.of(
            "png", "image/png",
            "jpg", "image/jpeg",
            "jpeg", "image/jpeg",
            "webp", "image/webp",
            "gif", "image/gif"
    );

    /** 允许的客户端 Content-Type 白名单（显式不含 image/svg+xml 与 text/html） */
    private static final Set<String> ALLOWED_CONTENT_TYPES = Set.of(
            "image/png",
            "image/jpeg",
            "image/jpg",
            "image/webp",
            "image/gif"
    );

    private final UploadProperties uploadProperties;

    public FileStorageService(UploadProperties uploadProperties) {
        this.uploadProperties = uploadProperties;
    }

    /**
     * 校验并保存上传图片到本地目录 {@code {dir}/{yyyyMM}/{uuid}.{ext}}。
     */
    public FileUploadVO storeImage(MultipartFile file, String scene) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException("上传文件不能为空");
        }
        if (file.getSize() > MAX_FILE_SIZE) {
            throw new BusinessException("上传文件过大，单个图片不能超过 5MB");
        }

        String ext = extractAndValidateExtension(file.getOriginalFilename());
        validateContentType(file.getContentType());

        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException ex) {
            log.error("读取上传文件失败", ex);
            throw new BusinessException(500, "读取上传文件失败，请重试");
        }

        if (bytes.length == 0) {
            throw new BusinessException("上传文件不能为空");
        }
        if (bytes.length > MAX_FILE_SIZE) {
            throw new BusinessException("上传文件过大，单个图片不能超过 5MB");
        }
        if (!matchesMagicBytes(ext, bytes)) {
            throw new BusinessException("文件内容与图片格式不匹配，仅支持 PNG、JPG、WEBP、GIF 图片");
        }

        String monthDir = YearMonth.now().format(MONTH_FORMAT);
        String filename = UUID.randomUUID().toString().replace("-", "") + "." + ext;

        Path baseDir = uploadProperties.resolveBaseDir();
        Path targetDir = baseDir.resolve(monthDir).normalize();
        Path targetFile = targetDir.resolve(filename).normalize();

        // 路径穿越防护：最终目标路径必须严格位于上传根目录之内
        if (!targetFile.startsWith(baseDir)) {
            throw new BusinessException("非法的文件存储路径");
        }

        try {
            Files.createDirectories(targetDir);
            Files.write(targetFile, bytes);
        } catch (IOException ex) {
            log.error("保存上传文件失败: {}", targetFile, ex);
            throw new BusinessException(500, "保存文件失败，请稍后重试");
        }

        String url = "/uploads/" + monthDir + "/" + filename;
        String canonicalContentType = ALLOWED_EXTENSIONS.get(ext);
        log.info("图片上传成功: scene={}, url={}, size={}", scene, url, bytes.length);
        return new FileUploadVO(url, filename, bytes.length, canonicalContentType);
    }

    private String extractAndValidateExtension(String originalFilename) {
        if (!StringUtils.hasText(originalFilename)) {
            throw new BusinessException("文件名不能为空");
        }
        // 只取纯文件名部分，防止客户端传入含路径分隔符的名称
        String cleanName = originalFilename.replace("\\", "/");
        int slashIdx = cleanName.lastIndexOf('/');
        if (slashIdx >= 0) {
            cleanName = cleanName.substring(slashIdx + 1);
        }
        int dotIdx = cleanName.lastIndexOf('.');
        if (dotIdx <= 0 || dotIdx == cleanName.length() - 1) {
            throw new BusinessException("仅支持 PNG、JPG、WEBP、GIF 格式的图片");
        }
        String ext = cleanName.substring(dotIdx + 1).toLowerCase(Locale.ROOT);
        if (!ALLOWED_EXTENSIONS.containsKey(ext)) {
            throw new BusinessException("不支持的文件类型（." + ext + "），仅支持 PNG、JPG、WEBP、GIF 图片");
        }
        return ext;
    }

    private void validateContentType(String contentType) {
        if (!StringUtils.hasText(contentType)) {
            throw new BusinessException("无法识别文件类型，仅支持 PNG、JPG、WEBP、GIF 图片");
        }
        String normalized = contentType.split(";")[0].trim().toLowerCase(Locale.ROOT);
        if (!ALLOWED_CONTENT_TYPES.contains(normalized)) {
            throw new BusinessException("不支持的 Content-Type：" + normalized + "，仅支持 PNG、JPG、WEBP、GIF 图片");
        }
    }

    /**
     * 校验文件头部魔数（Magic Bytes），防止伪造后缀或上传脚本/SVG。
     */
    private boolean matchesMagicBytes(String ext, byte[] bytes) {
        return switch (ext) {
            case "png" -> bytes.length >= 8
                    && (bytes[0] & 0xFF) == 0x89
                    && bytes[1] == 0x50
                    && bytes[2] == 0x4E
                    && bytes[3] == 0x47
                    && bytes[4] == 0x0D
                    && bytes[5] == 0x0A
                    && bytes[6] == 0x1A
                    && bytes[7] == 0x0A;
            case "jpg", "jpeg" -> bytes.length >= 3
                    && (bytes[0] & 0xFF) == 0xFF
                    && (bytes[1] & 0xFF) == 0xD8
                    && (bytes[2] & 0xFF) == 0xFF;
            case "gif" -> bytes.length >= 6
                    && bytes[0] == 'G'
                    && bytes[1] == 'I'
                    && bytes[2] == 'F'
                    && bytes[3] == '8'
                    && (bytes[4] == '7' || bytes[4] == '9')
                    && bytes[5] == 'a';
            case "webp" -> bytes.length >= 12
                    && bytes[0] == 'R'
                    && bytes[1] == 'I'
                    && bytes[2] == 'F'
                    && bytes[3] == 'F'
                    && bytes[8] == 'W'
                    && bytes[9] == 'E'
                    && bytes[10] == 'B'
                    && bytes[11] == 'P';
            default -> false;
        };
    }
}
