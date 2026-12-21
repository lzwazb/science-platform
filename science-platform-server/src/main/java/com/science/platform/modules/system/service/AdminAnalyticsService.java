package com.science.platform.modules.system.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.science.platform.modules.contribution.entity.KnowledgeContribution;
import com.science.platform.modules.contribution.mapper.KnowledgeContributionMapper;
import com.science.platform.modules.interaction.entity.InteractionComment;
import com.science.platform.modules.interaction.mapper.InteractionCommentMapper;
import com.science.platform.modules.knowledge.entity.ScienceArticle;
import com.science.platform.modules.knowledge.entity.ScienceCategory;
import com.science.platform.modules.knowledge.mapper.ScienceArticleMapper;
import com.science.platform.modules.knowledge.mapper.ScienceCategoryMapper;
import com.science.platform.modules.system.entity.SysOperationLog;
import com.science.platform.modules.system.mapper.SysOperationLogMapper;
import com.science.platform.modules.system.vo.AdminDashboardChartsVO;
import com.science.platform.modules.system.vo.AdminDashboardChartsVO.CategoryDistributionItem;
import com.science.platform.modules.system.vo.AdminDashboardChartsVO.ContributionStatusCounts;
import com.science.platform.modules.system.vo.AdminDashboardChartsVO.DailyTrendItem;
import com.science.platform.modules.system.vo.AdminDashboardChartsVO.ReviewStatusBreakdown;
import com.science.platform.modules.system.vo.AdminDashboardChartsVO.WorkStatusCounts;
import com.science.platform.modules.system.vo.OperationLogVO;
import com.science.platform.modules.user.entity.SysUser;
import com.science.platform.modules.user.mapper.SysUserMapper;
import com.science.platform.modules.work.entity.CreatorWork;
import com.science.platform.modules.work.mapper.CreatorWorkMapper;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 后台审计日志查询与仪表盘统计聚合服务。
 */
@Service
public class AdminAnalyticsService {

    private static final int TREND_DAYS = 14;
    private static final DateTimeFormatter MONTH_DAY = DateTimeFormatter.ofPattern("MM-dd");

    private final SysOperationLogMapper operationLogMapper;
    private final SysUserMapper sysUserMapper;
    private final ScienceCategoryMapper categoryMapper;
    private final ScienceArticleMapper articleMapper;
    private final CreatorWorkMapper workMapper;
    private final KnowledgeContributionMapper contributionMapper;
    private final InteractionCommentMapper commentMapper;

    public AdminAnalyticsService(SysOperationLogMapper operationLogMapper,
                                 SysUserMapper sysUserMapper,
                                 ScienceCategoryMapper categoryMapper,
                                 ScienceArticleMapper articleMapper,
                                 CreatorWorkMapper workMapper,
                                 KnowledgeContributionMapper contributionMapper,
                                 InteractionCommentMapper commentMapper) {
        this.operationLogMapper = operationLogMapper;
        this.sysUserMapper = sysUserMapper;
        this.categoryMapper = categoryMapper;
        this.articleMapper = articleMapper;
        this.workMapper = workMapper;
        this.contributionMapper = contributionMapper;
        this.commentMapper = commentMapper;
    }

    /**
     * 分页查询操作审计日志。
     */
    public IPage<OperationLogVO> pageOperationLogs(long page,
                                                   long size,
                                                   String module,
                                                   String action,
                                                   String keyword) {
        LambdaQueryWrapper<SysOperationLog> wrapper = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(module)) {
            wrapper.eq(SysOperationLog::getTargetType, module.trim());
        }
        if (StringUtils.hasText(action)) {
            wrapper.eq(SysOperationLog::getAction, action.trim());
        }
        if (StringUtils.hasText(keyword)) {
            String escaped = escapeLike(keyword.trim());
            String likeParam = "%" + escaped + "%";
            wrapper.and(q -> q.like(SysOperationLog::getDetail, escaped)
                    .or()
                    .like(SysOperationLog::getTargetType, escaped)
                    .or()
                    .like(SysOperationLog::getAction, escaped)
                    .or()
                    .exists("SELECT 1 FROM sys_user u WHERE u.id = sys_operation_log.operator_id "
                            + "AND (u.username LIKE {0} OR u.nickname LIKE {0})", likeParam));
        }
        wrapper.orderByDesc(SysOperationLog::getCreatedAt)
                .orderByDesc(SysOperationLog::getId);

        Page<SysOperationLog> result = operationLogMapper.selectPage(new Page<>(page, size), wrapper);
        List<SysOperationLog> rows = result.getRecords();

        Set<Long> operatorIds = rows.stream()
                .map(SysOperationLog::getOperatorId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, SysUser> operators = operatorIds.isEmpty()
                ? Collections.emptyMap()
                : sysUserMapper.selectBatchIds(operatorIds).stream()
                        .collect(Collectors.toMap(SysUser::getId, u -> u, (a, b) -> a));

        List<OperationLogVO> vos = rows.stream().map(row -> {
            OperationLogVO vo = new OperationLogVO();
            vo.setId(row.getId());
            vo.setOperatorId(row.getOperatorId());
            SysUser operator = row.getOperatorId() == null ? null : operators.get(row.getOperatorId());
            if (operator != null) {
                vo.setOperatorUsername(operator.getUsername());
                vo.setOperatorNickname(operator.getNickname());
            }
            vo.setModule(row.getTargetType());
            vo.setAction(row.getAction());
            vo.setTargetType(row.getTargetType());
            vo.setTargetId(row.getTargetId());
            vo.setDetail(row.getDetail());
            vo.setCreatedAt(row.getCreatedAt());
            return vo;
        }).toList();

        Page<OperationLogVO> voPage = new Page<>(result.getCurrent(), result.getSize(), result.getTotal());
        voPage.setRecords(vos);
        return voPage;
    }

    /**
     * 聚合后台仪表盘图表统计数据。
     */
    public AdminDashboardChartsVO getDashboardCharts() {
        return new AdminDashboardChartsVO(
                buildCategoryDistribution(),
                buildReviewStatusBreakdown(),
                buildRecentTrends());
    }

    private List<CategoryDistributionItem> buildCategoryDistribution() {
        List<ScienceCategory> categories = categoryMapper.selectList(
                new LambdaQueryWrapper<ScienceCategory>()
                        .eq(ScienceCategory::getType, "ARTICLE")
                        .eq(ScienceCategory::getStatus, "ENABLED")
                        .orderByAsc(ScienceCategory::getSortOrder)
                        .orderByAsc(ScienceCategory::getId));

        if (categories.isEmpty()) {
            return Collections.emptyList();
        }

        Map<Long, Long> articleCounts = articleMapper.selectList(
                        new LambdaQueryWrapper<ScienceArticle>()
                                .select(ScienceArticle::getCategoryId)
                                .eq(ScienceArticle::getStatus, "PUBLISHED")
                                .isNotNull(ScienceArticle::getCategoryId))
                .stream()
                .filter(a -> a.getCategoryId() != null)
                .collect(Collectors.groupingBy(ScienceArticle::getCategoryId, Collectors.counting()));

        Map<Long, Long> workCounts = workMapper.selectList(
                        new LambdaQueryWrapper<CreatorWork>()
                                .select(CreatorWork::getKnowledgeCategoryId)
                                .eq(CreatorWork::getStatus, "PUBLISHED")
                                .isNotNull(CreatorWork::getKnowledgeCategoryId))
                .stream()
                .filter(w -> w.getKnowledgeCategoryId() != null)
                .collect(Collectors.groupingBy(CreatorWork::getKnowledgeCategoryId, Collectors.counting()));

        return categories.stream()
                .map(cat -> new CategoryDistributionItem(
                        cat.getId(),
                        cat.getName(),
                        articleCounts.getOrDefault(cat.getId(), 0L),
                        workCounts.getOrDefault(cat.getId(), 0L)))
                .toList();
    }

    private ReviewStatusBreakdown buildReviewStatusBreakdown() {
        Map<String, Long> contribCounts = contributionMapper.selectList(
                        new LambdaQueryWrapper<KnowledgeContribution>()
                                .select(KnowledgeContribution::getStatus))
                .stream()
                .filter(c -> c.getStatus() != null)
                .collect(Collectors.groupingBy(KnowledgeContribution::getStatus, Collectors.counting()));

        ContributionStatusCounts contributions = new ContributionStatusCounts(
                contribCounts.getOrDefault("PENDING", 0L),
                contribCounts.getOrDefault("APPROVED", 0L),
                contribCounts.getOrDefault("REJECTED", 0L),
                contribCounts.getOrDefault("WITHDRAWN", 0L));

        Map<String, Long> workCounts = workMapper.selectList(
                        new LambdaQueryWrapper<CreatorWork>()
                                .select(CreatorWork::getStatus))
                .stream()
                .filter(w -> w.getStatus() != null)
                .collect(Collectors.groupingBy(CreatorWork::getStatus, Collectors.counting()));

        WorkStatusCounts works = new WorkStatusCounts(
                workCounts.getOrDefault("DRAFT", 0L),
                workCounts.getOrDefault("PENDING", 0L),
                workCounts.getOrDefault("PUBLISHED", 0L),
                workCounts.getOrDefault("REJECTED", 0L),
                workCounts.getOrDefault("OFFLINE", 0L));

        return new ReviewStatusBreakdown(contributions, works);
    }

    private List<DailyTrendItem> buildRecentTrends() {
        LocalDate today = LocalDate.now();
        LocalDate startDate = today.minusDays(TREND_DAYS - 1L);
        LocalDateTime startDateTime = startDate.atStartOfDay();

        Map<LocalDate, Long> contribByDay = contributionMapper.selectList(
                        new LambdaQueryWrapper<KnowledgeContribution>()
                                .select(KnowledgeContribution::getCreatedAt)
                                .ge(KnowledgeContribution::getCreatedAt, startDateTime))
                .stream()
                .filter(c -> c.getCreatedAt() != null)
                .collect(Collectors.groupingBy(c -> c.getCreatedAt().toLocalDate(), Collectors.counting()));

        Map<LocalDate, Long> workByDay = workMapper.selectList(
                        new LambdaQueryWrapper<CreatorWork>()
                                .select(CreatorWork::getCreatedAt)
                                .ge(CreatorWork::getCreatedAt, startDateTime))
                .stream()
                .filter(w -> w.getCreatedAt() != null)
                .collect(Collectors.groupingBy(w -> w.getCreatedAt().toLocalDate(), Collectors.counting()));

        Map<LocalDate, Long> commentByDay = commentMapper.selectList(
                        new LambdaQueryWrapper<InteractionComment>()
                                .select(InteractionComment::getCreatedAt)
                                .ne(InteractionComment::getStatus, "DELETED")
                                .ge(InteractionComment::getCreatedAt, startDateTime))
                .stream()
                .filter(c -> c.getCreatedAt() != null)
                .collect(Collectors.groupingBy(c -> c.getCreatedAt().toLocalDate(), Collectors.counting()));

        List<DailyTrendItem> items = new ArrayList<>(TREND_DAYS);
        for (int i = 0; i < TREND_DAYS; i++) {
            LocalDate day = startDate.plusDays(i);
            items.add(new DailyTrendItem(
                    day.format(MONTH_DAY),
                    contribByDay.getOrDefault(day, 0L),
                    workByDay.getOrDefault(day, 0L),
                    commentByDay.getOrDefault(day, 0L)));
        }
        return items;
    }

    private static String escapeLike(String keyword) {
        return keyword.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
