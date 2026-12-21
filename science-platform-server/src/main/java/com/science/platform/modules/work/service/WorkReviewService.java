package com.science.platform.modules.work.service;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.science.platform.common.exception.BusinessException;
import com.science.platform.modules.notification.service.NotificationService;
import com.science.platform.modules.system.service.OperationLogService;
import com.science.platform.modules.work.entity.CreatorWork;
import com.science.platform.modules.work.mapper.CreatorWorkMapper;
import com.science.platform.modules.work.vo.WorkDetailVO;
import com.science.platform.modules.work.vo.WorkListItemVO;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;

/**
 * 作品审核（评审员 / 管理员）。
 *
 * <p>审核对象是「他人提交的作品」；谁能进入这里由角色决定
 * （见 SecurityConfig 与 Controller 上的 {@code @PreAuthorize}）。</p>
 */
@Service
public class WorkReviewService {

    private final CreatorWorkMapper workMapper;
    private final WorkQueryService workQueryService;
    private final NotificationService notificationService;
    private final OperationLogService operationLogService;

    public WorkReviewService(CreatorWorkMapper workMapper,
                             WorkQueryService workQueryService,
                             NotificationService notificationService,
                             OperationLogService operationLogService) {
        this.workMapper = workMapper;
        this.workQueryService = workQueryService;
        this.notificationService = notificationService;
        this.operationLogService = operationLogService;
    }

    /**
     * 作品列表：未传 status 时默认看待审核（PENDING）；传 ALL（不区分大小写）时返回全部状态作品。
     */
    public IPage<WorkListItemVO> pageWorks(long page, long size, String status, String keyword) {
        String effectiveStatus;
        if (!StringUtils.hasText(status)) {
            effectiveStatus = WorkService.STATUS_PENDING;
        } else if ("ALL".equalsIgnoreCase(status.trim())) {
            effectiveStatus = null;
        } else {
            effectiveStatus = status.trim();
        }
        return workQueryService.pageForReview(page, size, effectiveStatus, keyword);
    }

    /**
     * 审核通过：作品可被公开访问。
     *
     * @param id         作品 ID
     * @param comment    审核意见，可为空
     * @param reviewerId 当前登录的评审员 ID
     */
    @Transactional
    public WorkDetailVO approve(Long id, String comment, Long reviewerId) {
        CreatorWork work = requirePendingWork(id);
        applyReviewResult(id, WorkService.STATUS_PENDING, WorkService.STATUS_PUBLISHED, reviewerId, comment);

        notificationService.send(
                work.getCreatorId(),
                "REVIEW_RESULT",
                "创意作品审核通过",
                "你的作品《" + work.getTitle() + "》已通过审核并公开。"
                        + (StringUtils.hasText(comment) ? "审核意见：" + comment.trim() : ""),
                "WORK",
                id);

        return workQueryService.getDetailAnyStatus(id);
    }

    /**
     * 审核驳回：必须填写意见，供作者修改后重新提交。
     */
    @Transactional
    public WorkDetailVO reject(Long id, String comment, Long reviewerId) {
        if (!StringUtils.hasText(comment)) {
            throw new BusinessException("驳回时必须填写审核意见");
        }
        CreatorWork work = requirePendingWork(id);
        applyReviewResult(id, WorkService.STATUS_PENDING, WorkService.STATUS_REJECTED, reviewerId, comment);

        notificationService.send(
                work.getCreatorId(),
                "REVIEW_RESULT",
                "创意作品未通过审核",
                "你的作品《" + work.getTitle() + "》未通过审核，审核意见：" + comment.trim(),
                "WORK",
                id);

        return workQueryService.getDetailAnyStatus(id);
    }

    /**
     * 下架已发布作品（处理违规内容时使用）。
     *
     * <p>下架后前台立即不可见，并给作者发一条站内通知说明原因——
     * 否则作者只会发现作品"凭空消失"。</p>
     */
    @Transactional
    public WorkDetailVO offline(Long id, String comment, Long operatorId) {
        CreatorWork work = workMapper.selectById(id);
        if (work == null) {
            throw BusinessException.notFound("作品不存在");
        }
        if (!WorkService.STATUS_PUBLISHED.equals(work.getStatus())) {
            throw new BusinessException("只有已发布的作品可以下架");
        }
        applyReviewResult(id, WorkService.STATUS_PUBLISHED, WorkService.STATUS_OFFLINE, operatorId, comment);

        notificationService.send(
                work.getCreatorId(),
                "REVIEW_RESULT",
                "作品已被下架",
                "你的作品《" + work.getTitle() + "》已被下架，前台不再展示。"
                        + (StringUtils.hasText(comment) ? "原因：" + comment.trim() : "如需了解原因请联系管理员。"),
                "WORK",
                id);

        operationLogService.record(operatorId, "WORK_OFFLINE", "WORK", id,
                "下架作品《" + work.getTitle() + "》"
                        + (StringUtils.hasText(comment) ? "：" + comment.trim() : ""));

        return workQueryService.getDetailAnyStatus(id);
    }

    /**
     * 重新上架已下架作品：恢复为已发布状态并在前台重新展示。
     *
     * <p>只有已下架（OFFLINE）的作品支持重新上架；操作通过 CAS 保证并发安全，
     * 成功后通知作者并写入操作日志。</p>
     */
    @Transactional
    public WorkDetailVO republish(Long id, String comment, Long operatorId) {
        CreatorWork work = workMapper.selectById(id);
        if (work == null) {
            throw BusinessException.notFound("作品不存在");
        }
        if (!WorkService.STATUS_OFFLINE.equals(work.getStatus())) {
            throw new BusinessException("只有已下架的作品可以重新上架");
        }
        applyReviewResult(id, WorkService.STATUS_OFFLINE, WorkService.STATUS_PUBLISHED, operatorId, comment);

        notificationService.send(
                work.getCreatorId(),
                "REVIEW_RESULT",
                "作品已重新上架",
                "你的作品《" + work.getTitle() + "》已重新上架，前台已恢复展示。"
                        + (StringUtils.hasText(comment) ? "说明：" + comment.trim() : ""),
                "WORK",
                id);

        operationLogService.record(operatorId, "WORK_REPUBLISH", "WORK", id,
                "重新上架作品《" + work.getTitle() + "》"
                        + (StringUtils.hasText(comment) ? "：" + comment.trim() : ""));

        return workQueryService.getDetailAnyStatus(id);
    }

    /**
     * 只允许处理待审核状态的作品。
     *
     * <p>这是防止「重复审批」的关键：如果审核接口可以作用于任意状态，
     * 两个评审员同时点通过就会产生状态错乱。要求操作前状态必须是 PENDING。</p>
     */
    private CreatorWork requirePendingWork(Long id) {
        CreatorWork work = workMapper.selectById(id);
        if (work == null) {
            throw BusinessException.notFound("作品不存在");
        }
        if (!WorkService.STATUS_PENDING.equals(work.getStatus())) {
            throw new BusinessException("该作品当前状态为 " + statusText(work.getStatus()) + "，不能进行审核");
        }
        return work;
    }

    /**
     * 写入审核结论。
     *
     * <p>用 {@code LambdaUpdateWrapper} 逐列 set 而不是 {@code updateById(entity)}：
     * MyBatis-Plus 默认 {@code NOT_NULL} 字段策略会跳过 null 字段，
     * 「通过但未填写意见」时旧意见就清不掉。</p>
     */
    private void applyReviewResult(Long id, String expectedStatus, String status, Long reviewerId, String comment) {
        LambdaUpdateWrapper<CreatorWork> wrapper = new LambdaUpdateWrapper<>();
        wrapper.eq(CreatorWork::getId, id)
                .eq(CreatorWork::getStatus, expectedStatus)
                .set(CreatorWork::getStatus, status)
                .set(CreatorWork::getReviewerId, reviewerId)
                .set(CreatorWork::getReviewComment, StringUtils.hasText(comment) ? comment.trim() : null)
                .set(CreatorWork::getReviewedAt, LocalDateTime.now())
                .set(CreatorWork::getUpdatedAt, LocalDateTime.now());
        int updated = workMapper.update(null, wrapper);
        if (updated == 0) {
            throw BusinessException.conflict("该作品状态已发生变化，请刷新后重试");
        }
    }

    private String statusText(String status) {
        return switch (status == null ? "" : status) {
            case "DRAFT" -> "草稿";
            case "PUBLISHED" -> "已发布";
            case "REJECTED" -> "已驳回";
            case "OFFLINE" -> "已下架";
            default -> status;
        };
    }
}
