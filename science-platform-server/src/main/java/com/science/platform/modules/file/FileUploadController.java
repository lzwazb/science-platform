package com.science.platform.modules.file;

import com.science.platform.common.ApiResponse;
import com.science.platform.modules.file.service.FileStorageService;
import com.science.platform.modules.file.vo.FileUploadVO;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * 本地图片上传接口（需登录）。
 */
@RestController
@RequestMapping("/api/v1/files")
@PreAuthorize("isAuthenticated()")
public class FileUploadController {

    private final FileStorageService fileStorageService;

    public FileUploadController(FileStorageService fileStorageService) {
        this.fileStorageService = fileStorageService;
    }

    /**
     * 上传图片（multipart/form-data）。
     *
     * @param file  图片文件（≤ 5MB，支持 png/jpg/jpeg/webp/gif）
     * @param scene 可选业务场景（avatar / cover / content）
     */
    @PostMapping("/upload")
    public ApiResponse<FileUploadVO> upload(
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "scene", required = false, defaultValue = "general") String scene) {
        return ApiResponse.success(fileStorageService.storeImage(file, scene));
    }
}
