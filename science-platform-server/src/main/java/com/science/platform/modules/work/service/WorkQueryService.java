package com.science.platform.modules.work.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.science.platform.common.exception.BusinessException;
import com.science.platform.modules.knowledge.entity.ScienceArticle;
import com.science.platform.modules.knowledge.entity.ScienceCategory;
import com.science.platform.modules.knowledge.mapper.ScienceArticleMapper;
import com.science.platform.modules.knowledge.mapper.ScienceCategoryMapper;
import com.science.platform.modules.user.entity.SysUser;
import com.science.platform.modules.user.mapper.SysUserMapper;
import com.science.platform.modules.work.entity.CreatorWork;
import com.science.platform.modules.work.mapper.CreatorWorkMapper;
import com.science.platform.modules.work.vo.ArticleBriefVO;
import com.science.platform.modules.work.vo.WorkBriefVO;
import com.science.platform.modules.work.vo.WorkDetailVO;
import com.science.platform.modules.work.vo.WorkListItemVO;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 作品只读查询：公开列表 / 详情、我的作品、审核列表，以及文章详情页需要的关联作品。
 *
 * <p>公开口径：只返回 {@code status = PUBLISHED} 且未删除的作品。
 * 草稿、待审核、已驳回、已下架的作品对游客与普通用户都不可见。</p>
 */
@Service
public class WorkQueryService {

    /** 公开可见的作品状态 */
    public static final String STATUS_PUBLISHED = "PUBLISHED";
    public static final String STATUS_PENDING = "PENDING";

    private final CreatorWorkMapper workMapper;
    private final ScienceArticleMapper articleMapper;
    private final ScienceCategoryMapper categoryMapper;
    private final SysUserMapper sysUserMapper;

    public WorkQueryService(CreatorWorkMapper workMapper,
                            ScienceArticleMapper articleMapper,
                            ScienceCategoryMapper categoryMapper,
                            SysUserMapper sysUserMapper) {
        this.workMapper = workMapper;
        this.articleMapper = articleMapper;
        this.categoryMapper = categoryMapper;
        this.sysUserMapper = sysUserMapper;
    }

    /**
     * 公开作品分页（默认按审核通过时间倒序）。
     */
    public IPage<WorkListItemVO> pagePublished(long page,
                                               long size,
                                               Long categoryId,
                                               Long knowledgeCategoryId,
                                               Long creatorId,
                                               String keyword) {
        return pagePublished(page, size, categoryId, knowledgeCategoryId, creatorId, keyword, "latest");
    }

    /**
     * 公开作品分页，支持最新与热门传播排序（latest / hot）。
     *
     * @param page                页码
     * @param size                每页条数
     * @param categoryId          形态分类筛选（WORK 类型）
     * @param knowledgeCategoryId 学科筛选（ARTICLE 类型）
     * @param creatorId           作者筛选
     * @param keyword             关键词，匹配标题或简介
     * @param sortBy              排序：latest（默认）/ hot（按浏览量与分享热度倒序）
     */
    public IPage<WorkListItemVO> pagePublished(long page,
                                               long size,
                                               Long categoryId,
                                               Long knowledgeCategoryId,
                                               Long creatorId,
                                               String keyword,
                                               String sortBy) {
        LambdaQueryWrapper<CreatorWork> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(CreatorWork::getStatus, STATUS_PUBLISHED);

        if (categoryId != null) {
            wrapper.eq(CreatorWork::getCategoryId, categoryId);
        }
        if (knowledgeCategoryId != null) {
            wrapper.eq(CreatorWork::getKnowledgeCategoryId, knowledgeCategoryId);
        }
        if (creatorId != null) {
            wrapper.eq(CreatorWork::getCreatorId, creatorId);
        }
        if (StringUtils.hasText(keyword)) {
            String escaped = escapeLike(keyword.trim());
            wrapper.and(q -> q.like(CreatorWork::getTitle, escaped)
                    .or()
                    .like(CreatorWork::getDescription, escaped));
        }

        if ("hot".equalsIgnoreCase(sortBy)) {
            wrapper.orderByDesc(CreatorWork::getViewCount)
                    .orderByDesc(CreatorWork::getShareCount)
                    .orderByDesc(CreatorWork::getId);
        } else {
            wrapper.orderByDesc(CreatorWork::getReviewedAt).orderByDesc(CreatorWork::getId);
        }

        Page<CreatorWork> result = workMapper.selectPage(new Page<>(page, size), wrapper);
        Page<WorkListItemVO> voPage = new Page<>(result.getCurrent(), result.getSize(), result.getTotal());
        voPage.setRecords(toListItems(result.getRecords()));
        return voPage;
    }

    /**
     * 公开作品详情，阅读量 +1。
     */
    public WorkDetailVO getPublishedDetail(Long id) {
        CreatorWork work = workMapper.selectById(id);
        if (work == null || !STATUS_PUBLISHED.equals(work.getStatus())) {
            throw BusinessException.notFound("作品不存在或未发布");
        }

        workMapper.increaseViewCount(work.getId());
        work.setViewCount((work.getViewCount() == null ? 0 : work.getViewCount()) + 1);
        return toDetail(work);
    }

    /**
     * 我的作品分页。
     *
     * @param creatorId 创作者 ID，必须来自认证上下文
     * @param status    状态筛选，可为空
     */
    public IPage<WorkListItemVO> pageMine(Long creatorId, long page, long size, String status) {
        LambdaQueryWrapper<CreatorWork> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(CreatorWork::getCreatorId, creatorId);
        if (StringUtils.hasText(status)) {
            wrapper.eq(CreatorWork::getStatus, status);
        }
        wrapper.orderByDesc(CreatorWork::getId);

        Page<CreatorWork> result = workMapper.selectPage(new Page<>(page, size), wrapper);
        Page<WorkListItemVO> voPage = new Page<>(result.getCurrent(), result.getSize(), result.getTotal());
        voPage.setRecords(toListItems(result.getRecords()));
        return voPage;
    }

    /**
     * 后台 / 审核工作台的作品分页，可跨创作者查询。
     */
    public IPage<WorkListItemVO> pageForReview(long page, long size, String status, String keyword) {
        LambdaQueryWrapper<CreatorWork> wrapper = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(status)) {
            wrapper.eq(CreatorWork::getStatus, status);
        }
        if (StringUtils.hasText(keyword)) {
            String escaped = escapeLike(keyword.trim());
            wrapper.and(q -> q.like(CreatorWork::getTitle, escaped)
                    .or()
                    .like(CreatorWork::getDescription, escaped));
        }
        wrapper.orderByAsc(CreatorWork::getCreatedAt).orderByAsc(CreatorWork::getId);

        Page<CreatorWork> result = workMapper.selectPage(new Page<>(page, size), wrapper);
        Page<WorkListItemVO> voPage = new Page<>(result.getCurrent(), result.getSize(), result.getTotal());
        voPage.setRecords(toListItems(result.getRecords()));
        return voPage;
    }

    /**
     * 查询作品详情，不限状态。调用方需自行保证权限（作者本人或评审/管理员）。
     */
    public WorkDetailVO getDetailAnyStatus(Long id) {
        CreatorWork work = workMapper.selectById(id);
        if (work == null) {
            throw BusinessException.notFound("作品不存在");
        }
        return toDetail(work);
    }

    /**
     * 查询某篇文章关联的、已发布的作品（用于文章详情页「相关创意作品」）。
     */
    public List<WorkBriefVO> findPublishedWorksOfArticle(Long articleId) {
        // 作品不再直接挂文章，改为按「文章所属学科」找同分类作品
        ScienceArticle article = articleMapper.selectById(articleId);
        if (article == null || article.getCategoryId() == null) {
            return Collections.emptyList();
        }
        LambdaQueryWrapper<CreatorWork> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(CreatorWork::getKnowledgeCategoryId, article.getCategoryId())
                .eq(CreatorWork::getStatus, STATUS_PUBLISHED)
                .eq(CreatorWork::getDeleted, 0)
                .orderByDesc(CreatorWork::getId)
                .last("LIMIT 4");

        List<CreatorWork> works = workMapper.selectList(wrapper);
        if (works.isEmpty()) {
            return Collections.emptyList();
        }

        Map<Long, String> creatorNames = creatorNameMap(works);
        return works.stream().map(work -> {
            WorkBriefVO vo = new WorkBriefVO();
            vo.setId(work.getId());
            vo.setTitle(work.getTitle());
            vo.setDescription(work.getDescription());
            vo.setCoverUrl(work.getCoverUrl());
            vo.setCreatorName(creatorNames.get(work.getCreatorId()));
            return vo;
        }).toList();
    }

    /**
     * 查询同一知识分类下的其它已发布科普文章。
     */
    public List<ArticleBriefVO> findArticlesByCategory(Long knowledgeCategoryId) {
        if (knowledgeCategoryId == null) {
            return Collections.emptyList();
        }
        LambdaQueryWrapper<ScienceArticle> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(ScienceArticle::getCategoryId, knowledgeCategoryId)
                .eq(ScienceArticle::getStatus, "PUBLISHED")
                .eq(ScienceArticle::getDeleted, 0)
                .orderByDesc(ScienceArticle::getPublishedAt)
                .last("LIMIT 4");
        List<ScienceArticle> articles = articleMapper.selectList(wrapper);
        if (articles.isEmpty()) {
            return Collections.emptyList();
        }
        Map<Long, String> categoryNames = categoryNameMap(articles);
        Map<Long, String> authorNames = authorNameMapOfArticles(articles);
        return articles.stream().map(article -> {
            ArticleBriefVO vo = new ArticleBriefVO();
            vo.setId(article.getId());
            vo.setTitle(article.getTitle());
            vo.setSummary(article.getSummary());
            vo.setCoverUrl(article.getCoverUrl());
            vo.setCategoryName(categoryNames.get(article.getCategoryId()));
            vo.setAuthorName(authorNames.get(article.getAuthorId()));
            vo.setViewCount(article.getViewCount());
            return vo;
        }).toList();
    }

    private Map<Long, String> authorNameMapOfArticles(List<ScienceArticle> articles) {
        Set<Long> authorIds = articles.stream()
                .map(ScienceArticle::getAuthorId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        if (authorIds.isEmpty()) {
            return Collections.emptyMap();
        }
        return sysUserMapper.selectBatchIds(authorIds).stream()
                .collect(Collectors.toMap(SysUser::getId, SysUser::getNickname, (a, b) -> a));
    }

    /**
     * 反查：某个知识分类下有哪些已发布作品（文章详情页用）。
     */
    public List<WorkListItemVO> listPublishedByKnowledgeCategory(Long knowledgeCategoryId, int limit) {
        if (knowledgeCategoryId == null) {
            return Collections.emptyList();
        }
        LambdaQueryWrapper<CreatorWork> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(CreatorWork::getKnowledgeCategoryId, knowledgeCategoryId)
                .eq(CreatorWork::getStatus, "PUBLISHED")
                .eq(CreatorWork::getDeleted, 0)
                .orderByDesc(CreatorWork::getViewCount)
                .last("LIMIT " + limit);
        return toListItems(workMapper.selectList(wrapper));
    }

    /**
     * 批量转列表项：分类名、作者名一次补齐。
     */
    public List<WorkListItemVO> toListItems(List<CreatorWork> works) {
        if (works == null || works.isEmpty()) {
            return Collections.emptyList();
        }

        Map<Long, String> categoryNames = categoryNameMapOfWorks(works);
        Map<Long, String> creatorNames = creatorNameMap(works);

        return works.stream().map(work -> {
            WorkListItemVO vo = new WorkListItemVO();
            vo.setId(work.getId());
            vo.setTitle(work.getTitle());
            vo.setDescription(work.getDescription());
            vo.setCoverUrl(work.getCoverUrl());
            vo.setCategoryId(work.getCategoryId());
            vo.setCategoryName(categoryNames.get(work.getCategoryId()));
            vo.setCreatorId(work.getCreatorId());
            vo.setCreatorName(creatorNames.get(work.getCreatorId()));
            vo.setStatus(work.getStatus());
            vo.setViewCount(work.getViewCount());
            vo.setShareCount(work.getShareCount() == null ? 0 : work.getShareCount());
            vo.setReviewComment(work.getReviewComment());
            vo.setReviewedAt(work.getReviewedAt());
            vo.setCreatedAt(work.getCreatedAt());
            vo.setUpdatedAt(work.getUpdatedAt());

            vo.setKnowledgeCategoryId(work.getKnowledgeCategoryId());
            vo.setKnowledgeCategoryName(categoryNames.get(work.getKnowledgeCategoryId()));
            return vo;
        }).toList();
    }

    private String knowledgeCategoryNameOf(Long knowledgeCategoryId) {
        if (knowledgeCategoryId == null) {
            return null;
        }
        ScienceCategory category = categoryMapper.selectById(knowledgeCategoryId);
        return category == null ? null : category.getName();
    }

    private WorkDetailVO toDetail(CreatorWork work) {
        WorkDetailVO vo = new WorkDetailVO();
        vo.setId(work.getId());
        vo.setTitle(work.getTitle());
        vo.setDescription(work.getDescription());
        vo.setContent(work.getContent());
        vo.setCoverUrl(work.getCoverUrl());
        vo.setCategoryId(work.getCategoryId());
        vo.setCreatorId(work.getCreatorId());
        vo.setStatus(work.getStatus());
        vo.setReviewComment(work.getReviewComment());
        vo.setReviewedAt(work.getReviewedAt());
        vo.setViewCount(work.getViewCount());
        vo.setShareCount(work.getShareCount() == null ? 0 : work.getShareCount());
        vo.setCreatedAt(work.getCreatedAt());
        vo.setUpdatedAt(work.getUpdatedAt());

        if (work.getCategoryId() != null) {
            ScienceCategory category = categoryMapper.selectById(work.getCategoryId());
            vo.setCategoryName(category == null ? null : category.getName());
        }
        SysUser creator = sysUserMapper.selectById(work.getCreatorId());
        if (creator != null) {
            vo.setCreatorName(creator.getNickname());
            vo.setCreatorBio(creator.getBio());
        }
        vo.setKnowledgeCategoryId(work.getKnowledgeCategoryId());
        vo.setKnowledgeCategoryName(knowledgeCategoryNameOf(work.getKnowledgeCategoryId()));
        vo.setArticles(findArticlesByCategory(work.getKnowledgeCategoryId()));
        return vo;
    }

    private Map<Long, String> categoryNameMapOfWorks(List<CreatorWork> works) {
        Set<Long> ids = works.stream()
                .flatMap(w -> java.util.stream.Stream.of(w.getCategoryId(), w.getKnowledgeCategoryId()))
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        if (ids.isEmpty()) {
            return Collections.emptyMap();
        }
        return categoryMapper.selectBatchIds(ids).stream()
                .collect(Collectors.toMap(ScienceCategory::getId, ScienceCategory::getName, (a, b) -> a));
    }

    private Map<Long, String> categoryNameMap(List<ScienceArticle> articles) {
        Set<Long> ids = articles.stream()
                .map(ScienceArticle::getCategoryId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        if (ids.isEmpty()) {
            return Collections.emptyMap();
        }
        return categoryMapper.selectBatchIds(ids).stream()
                .collect(Collectors.toMap(ScienceCategory::getId, ScienceCategory::getName));
    }

    private Map<Long, String> creatorNameMap(List<CreatorWork> works) {
        Set<Long> ids = works.stream()
                .map(CreatorWork::getCreatorId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        if (ids.isEmpty()) {
            return Collections.emptyMap();
        }
        return sysUserMapper.selectBatchIds(ids).stream()
                .collect(Collectors.toMap(SysUser::getId, SysUser::getNickname));
    }

    static String escapeLike(String keyword) {
        return keyword.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
