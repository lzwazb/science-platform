package com.science.platform.modules.system.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.science.platform.modules.contribution.entity.KnowledgeContribution;
import com.science.platform.modules.contribution.mapper.KnowledgeContributionMapper;
import com.science.platform.modules.event.entity.CreativeEvent;
import com.science.platform.modules.event.mapper.CreativeEventMapper;
import com.science.platform.modules.knowledge.entity.ScienceArticle;
import com.science.platform.modules.knowledge.mapper.ScienceArticleMapper;
import com.science.platform.modules.system.vo.ContributorRankVO;
import com.science.platform.modules.system.vo.SiteStatsVO;
import com.science.platform.modules.user.entity.SysUser;
import com.science.platform.modules.user.mapper.SysUserMapper;
import com.science.platform.modules.work.entity.CreatorWork;
import com.science.platform.modules.work.mapper.CreatorWorkMapper;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 首页数据概览。
 *
 * <p>只统计「前台可见」的内容：草稿、待审、已下架的一律不计入，
 * 否则首页会出现「显示 10 篇但点进去只有 8 篇」的落差。</p>
 */
@Service
public class SiteStatsService {

    private static final int DEFAULT_CONTRIBUTOR_LIMIT = 5;
    private static final int MAX_CONTRIBUTOR_LIMIT = 20;

    private final ScienceArticleMapper articleMapper;
    private final CreatorWorkMapper workMapper;
    private final CreativeEventMapper eventMapper;
    private final KnowledgeContributionMapper contributionMapper;
    private final SysUserMapper sysUserMapper;

    public SiteStatsService(ScienceArticleMapper articleMapper,
                            CreatorWorkMapper workMapper,
                            CreativeEventMapper eventMapper,
                            KnowledgeContributionMapper contributionMapper,
                            SysUserMapper sysUserMapper) {
        this.articleMapper = articleMapper;
        this.workMapper = workMapper;
        this.eventMapper = eventMapper;
        this.contributionMapper = contributionMapper;
        this.sysUserMapper = sysUserMapper;
    }

    /**
     * 统计首页展示用的五项数字。
     */
    public SiteStatsVO stats() {
        SiteStatsVO vo = new SiteStatsVO();

        vo.setArticleCount(articleMapper.selectCount(
                new LambdaQueryWrapper<ScienceArticle>()
                        .eq(ScienceArticle::getStatus, "PUBLISHED")));

        vo.setWorkCount(workMapper.selectCount(
                new LambdaQueryWrapper<CreatorWork>()
                        .eq(CreatorWork::getStatus, "PUBLISHED")));

        // 活动统计「前台可见」的口径：已结束的活动在活动列表里仍然可见，
        // 所以要算进来，否则首页显示 1 个、点进去看到 2 个会对不上
        vo.setEventCount(eventMapper.selectCount(
                new LambdaQueryWrapper<CreativeEvent>()
                        .in(CreativeEvent::getStatus, "PUBLISHED", "CLOSED")));

        vo.setAdoptedContributionCount(contributionMapper.selectCount(
                new LambdaQueryWrapper<KnowledgeContribution>()
                        .eq(KnowledgeContribution::getStatus, "APPROVED")));

        // 创作者人数：按已发布作品的作者去重，反映「真正产出了内容的人」
        Set<Long> creatorIds = workMapper.selectList(
                        new LambdaQueryWrapper<CreatorWork>()
                                .eq(CreatorWork::getStatus, "PUBLISHED")
                                .select(CreatorWork::getCreatorId))
                .stream()
                .map(CreatorWork::getCreatorId)
                .collect(Collectors.toSet());
        vo.setCreatorCount(creatorIds.size());

        return vo;
    }

    /**
     * 知识共创贡献榜：按已采纳的知识建议条数倒序统计活跃共创者。
     *
     * @param limit 返回条数，自动限制在 1..20 之间
     */
    public List<ContributorRankVO> listTopContributors(Integer limit) {
        int safeLimit = limit == null ? DEFAULT_CONTRIBUTOR_LIMIT
                : Math.max(1, Math.min(limit, MAX_CONTRIBUTOR_LIMIT));

        List<KnowledgeContribution> approved = contributionMapper.selectList(
                new LambdaQueryWrapper<KnowledgeContribution>()
                        .eq(KnowledgeContribution::getStatus, "APPROVED")
                        .select(KnowledgeContribution::getSubmitterId,
                                KnowledgeContribution::getReviewedAt,
                                KnowledgeContribution::getCreatedAt));
        if (approved.isEmpty()) {
            return Collections.emptyList();
        }

        Map<Long, List<KnowledgeContribution>> grouped = approved.stream()
                .filter(c -> c.getSubmitterId() != null)
                .collect(Collectors.groupingBy(KnowledgeContribution::getSubmitterId));
        if (grouped.isEmpty()) {
            return Collections.emptyList();
        }

        Map<Long, SysUser> users = sysUserMapper.selectBatchIds(grouped.keySet()).stream()
                .collect(Collectors.toMap(SysUser::getId, Function.identity()));

        return grouped.entrySet().stream()
                .map(entry -> {
                    Long userId = entry.getKey();
                    SysUser user = users.get(userId);
                    if (user == null) {
                        return null;
                    }
                    List<KnowledgeContribution> list = entry.getValue();
                    LocalDateTime latestAdoptedAt = list.stream()
                            .map(c -> c.getReviewedAt() != null ? c.getReviewedAt() : c.getCreatedAt())
                            .filter(Objects::nonNull)
                            .max(LocalDateTime::compareTo)
                            .orElse(null);

                    ContributorRankVO vo = new ContributorRankVO();
                    vo.setUserId(userId);
                    vo.setNickname(user.getNickname());
                    vo.setBio(user.getBio());
                    vo.setAdoptedCount(list.size());
                    vo.setLatestAdoptedAt(latestAdoptedAt);
                    return vo;
                })
                .filter(Objects::nonNull)
                .sorted(Comparator.comparing(ContributorRankVO::getAdoptedCount, Comparator.reverseOrder())
                        .thenComparing(ContributorRankVO::getLatestAdoptedAt,
                                Comparator.nullsLast(Comparator.reverseOrder()))
                        .thenComparing(ContributorRankVO::getUserId))
                .limit(safeLimit)
                .toList();
    }
}
