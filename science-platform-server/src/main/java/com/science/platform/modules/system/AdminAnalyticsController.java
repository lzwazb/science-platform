package com.science.platform.modules.system;

import com.science.platform.common.ApiResponse;
import com.science.platform.common.PageResult;
import com.science.platform.modules.system.service.AdminAnalyticsService;
import com.science.platform.modules.system.vo.AdminDashboardChartsVO;
import com.science.platform.modules.system.vo.OperationLogVO;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 后台审计日志与仪表盘可视化统计接口（管理员 / 超级管理员）。
 */
@RestController
@RequestMapping("/api/v1/admin")
@PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN')")
public class AdminAnalyticsController {

    private final AdminAnalyticsService analyticsService;

    public AdminAnalyticsController(AdminAnalyticsService analyticsService) {
        this.analyticsService = analyticsService;
    }

    /**
     * 操作审计日志分页查询。
     */
    @GetMapping("/operation-logs")
    public ApiResponse<PageResult<OperationLogVO>> operationLogs(
            @RequestParam(defaultValue = "1") long page,
            @RequestParam(defaultValue = "20") long size,
            @RequestParam(required = false) String module,
            @RequestParam(required = false) String action,
            @RequestParam(required = false) String keyword) {
        return ApiResponse.success(PageResult.of(
                analyticsService.pageOperationLogs(page, size, module, action, keyword)));
    }

    /**
     * 后台仪表盘可视化图表聚合统计。
     */
    @GetMapping("/dashboard/charts")
    public ApiResponse<AdminDashboardChartsVO> dashboardCharts() {
        return ApiResponse.success(analyticsService.getDashboardCharts());
    }
}
