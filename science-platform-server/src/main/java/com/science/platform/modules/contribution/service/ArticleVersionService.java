package com.science.platform.modules.contribution.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.science.platform.common.exception.BusinessException;
import com.science.platform.modules.contribution.entity.ArticleVersion;
import com.science.platform.modules.contribution.mapper.ArticleVersionMapper;
import com.science.platform.modules.contribution.vo.ArticleVersionDetailVO;
import com.science.platform.modules.contribution.vo.ArticleVersionListItemVO;
import com.science.platform.modules.knowledge.entity.ScienceArticle;
import com.science.platform.modules.knowledge.mapper.ScienceArticleMapper;
import com.science.platform.modules.system.service.OperationLogService;
import com.science.platform.modules.user.entity.SysUser;
import com.science.platform.modules.user.mapper.SysUserMapper;
import com.science.platform.security.LoginUser;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 文章历史版本查询。
 *
 * <p>版本列表按版本号倒序返回（最新在前），不包含文章当前版本本身——
 * 当前版本应该看文章详情，本表只存「已被覆盖的旧内容」。</p>
 */
@Service
public class ArticleVersionService {

    private static final Set<String> PRIVILEGED_ROLES =
            Set.of("ROLE_REVIEWER", "ROLE_ADMIN", "ROLE_SUPER_ADMIN");

    private final ArticleVersionMapper versionMapper;
    private final ScienceArticleMapper articleMapper;
    private final SysUserMapper sysUserMapper;
    private final OperationLogService operationLogService;

    public ArticleVersionService(ArticleVersionMapper versionMapper,
                                 ScienceArticleMapper articleMapper,
                                 SysUserMapper sysUserMapper,
                                 OperationLogService operationLogService) {
        this.versionMapper = versionMapper;
        this.articleMapper = articleMapper;
        this.sysUserMapper = sysUserMapper;
        this.operationLogService = operationLogService;
    }

    /**
     * 查询某篇文章的历史版本列表。
     *
     * @param articleId 文章 ID
     */
    public List<ArticleVersionListItemVO> listVersions(Long articleId) {
        ScienceArticle article = requireVisibleArticle(articleId);
        return listVersionsOf(article);
    }

    private List<ArticleVersionListItemVO> listVersionsOf(ScienceArticle article) {
        LambdaQueryWrapper<ArticleVersion> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(ArticleVersion::getArticleId, article.getId())
                .orderByDesc(ArticleVersion::getVersionNo);

        List<ArticleVersion> versions = versionMapper.selectList(wrapper);
        if (versions.isEmpty()) {
            return Collections.emptyList();
        }

        Set<Long> operatorIds = versions.stream()
                .map(ArticleVersion::getOperatorId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, String> operatorNames = operatorIds.isEmpty()
                ? Collections.emptyMap()
                : sysUserMapper.selectBatchIds(operatorIds).stream()
                        .collect(Collectors.toMap(SysUser::getId, SysUser::getNickname));

        return versions.stream().map(version -> {
            ArticleVersionListItemVO vo = new ArticleVersionListItemVO();
            vo.setId(version.getId());
            vo.setArticleId(version.getArticleId());
            vo.setVersionNo(version.getVersionNo());
            vo.setChangeNote(version.getChangeNote());
            vo.setOperatorId(version.getOperatorId());
            vo.setOperatorName(operatorNames.get(version.getOperatorId()));
            vo.setSourceContributionId(version.getSourceContributionId());
            vo.setCreatedAt(version.getCreatedAt());
            return vo;
        }).toList();
    }

    /**
     * 查询某个具体版本的内容快照。
     *
     * @param articleId 文章 ID
     * @param versionNo 版本号
     */
    public ArticleVersionDetailVO getVersion(Long articleId, Integer versionNo) {
        ScienceArticle article = requireVisibleArticle(articleId);

        LambdaQueryWrapper<ArticleVersion> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(ArticleVersion::getArticleId, articleId)
                .eq(ArticleVersion::getVersionNo, versionNo);
        ArticleVersion version = versionMapper.selectOne(wrapper);
        if (version == null) {
            throw BusinessException.notFound("该版本不存在");
        }

        ArticleVersionDetailVO vo = new ArticleVersionDetailVO();
        vo.setId(version.getId());
        vo.setArticleId(version.getArticleId());
        vo.setArticleTitle(article.getTitle());
        vo.setVersionNo(version.getVersionNo());
        vo.setTitleSnapshot(version.getTitleSnapshot());
        vo.setSummarySnapshot(version.getSummarySnapshot());
        vo.setContentSnapshot(version.getContentSnapshot());
        vo.setChangeNote(version.getChangeNote());
        vo.setOperatorId(version.getOperatorId());
        vo.setSourceContributionId(version.getSourceContributionId());
        vo.setCreatedAt(version.getCreatedAt());

        if (version.getOperatorId() != null) {
            SysUser operator = sysUserMapper.selectById(version.getOperatorId());
            if (operator != null) {
                vo.setOperatorName(operator.getNickname());
            }
        }
        return vo;
    }

    /**
     * 将文章恢复至指定历史版本（只追加快照，不抹除任何历史记录）。
     *
     * <p>通过行锁 {@code selectByIdForUpdate} 与唯一索引双重防并发：
     * 先把回滚前的当前版本存入 {@code article_version}，再将文章正文/标题/摘要
     * 恢复为目标历史快照并递增 {@code version_no}，最后记录审计日志。</p>
     */
    @Transactional
    public int restoreVersion(Long articleId, Integer targetVersionNo, String reason, Long operatorId) {
        ScienceArticle article = articleMapper.selectByIdForUpdate(articleId);
        if (article == null) {
            throw BusinessException.notFound("文章不存在");
        }

        LambdaQueryWrapper<ArticleVersion> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(ArticleVersion::getArticleId, articleId)
                .eq(ArticleVersion::getVersionNo, targetVersionNo);
        ArticleVersion target = versionMapper.selectOne(wrapper);
        if (target == null) {
            throw BusinessException.notFound("该历史版本不存在");
        }

        int currentVersion = article.getVersionNo() == null ? 1 : article.getVersionNo();
        String trimmedReason = StringUtils.hasText(reason) ? reason.trim() : null;
        LocalDateTime now = LocalDateTime.now();

        // 1. 将回滚前的当前版本留存为历史快照，保证版本链可追溯
        ArticleVersion archive = new ArticleVersion();
        archive.setArticleId(articleId);
        archive.setVersionNo(currentVersion);
        archive.setTitleSnapshot(article.getTitle());
        archive.setSummarySnapshot(article.getSummary());
        archive.setContentSnapshot(article.getContent());
        archive.setChangeNote("回滚至第 " + targetVersionNo + " 版前自动归档"
                + (trimmedReason != null ? "（原因：" + trimmedReason + "）" : ""));
        archive.setOperatorId(operatorId);
        archive.setSourceContributionId(null);
        archive.setCreatedAt(now);
        try {
            versionMapper.insert(archive);
        } catch (DuplicateKeyException ex) {
            throw BusinessException.conflict("文章版本正在更新，请刷新后重试");
        }

        // 2. 用目标快照恢复文章并递增版本号
        String restoredTitle = StringUtils.hasText(target.getTitleSnapshot())
                ? target.getTitleSnapshot()
                : article.getTitle();
        int newVersion = currentVersion + 1;

        LambdaUpdateWrapper<ScienceArticle> updateWrapper = new LambdaUpdateWrapper<>();
        updateWrapper.eq(ScienceArticle::getId, articleId)
                .set(ScienceArticle::getTitle, restoredTitle)
                .set(ScienceArticle::getSummary, target.getSummarySnapshot())
                .set(ScienceArticle::getContent, target.getContentSnapshot())
                .set(ScienceArticle::getVersionNo, newVersion)
                .set(ScienceArticle::getUpdatedAt, now);
        articleMapper.update(null, updateWrapper);

        // 3. 记录操作审计日志
        operationLogService.record(operatorId, "ARTICLE_VERSION_RESTORE", "ARTICLE", articleId,
                "将文章《" + restoredTitle + "》从第 " + currentVersion + " 版回滚至第 "
                        + targetVersionNo + " 版（新版本号 v" + newVersion + "）"
                        + (trimmedReason != null ? "：" + trimmedReason : ""));

        return newVersion;
    }

    /**
     * 校验文章可访问：已发布文章对所有人开放版本历史；
     * 未发布文章只对评审员及以上开放，避免草稿内容提前泄漏。
     */
    private ScienceArticle requireVisibleArticle(Long articleId) {
        ScienceArticle article = articleMapper.selectById(articleId);
        if (article == null) {
            throw BusinessException.notFound("文章不存在");
        }
        if ("PUBLISHED".equals(article.getStatus())) {
            return article;
        }
        if (!currentUserHasReviewPrivilege()) {
            throw BusinessException.notFound("文章不存在");
        }
        return article;
    }

    private boolean currentUserHasReviewPrivilege() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof LoginUser)) {
            return false;
        }
        for (GrantedAuthority authority : authentication.getAuthorities()) {
            if (PRIVILEGED_ROLES.contains(authority.getAuthority())) {
                return true;
            }
        }
        return false;
    }
}
