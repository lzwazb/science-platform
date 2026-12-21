package com.science.platform.modules.system.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * 后台仪表盘可视化图表聚合数据。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class AdminDashboardChartsVO {

    private List<CategoryDistributionItem> categoryDistribution;

    private ReviewStatusBreakdown reviewStatusBreakdown;

    private List<DailyTrendItem> recentTrends;

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CategoryDistributionItem {
        private Long categoryId;
        private String categoryName;
        private long articleCount;
        private long workCount;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ReviewStatusBreakdown {
        private ContributionStatusCounts contributions;
        private WorkStatusCounts works;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ContributionStatusCounts {
        private long pending;
        private long approved;
        private long rejected;
        private long withdrawn;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class WorkStatusCounts {
        private long draft;
        private long pending;
        private long approved;
        private long rejected;
        private long offline;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class DailyTrendItem {
        /** 日期，格式 MM-dd */
        private String date;
        private long contributions;
        private long works;
        private long comments;
    }
}
