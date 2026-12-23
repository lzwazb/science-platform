package com.science.platform.modules.interaction.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.science.platform.common.exception.BusinessException;
import com.science.platform.modules.interaction.dto.CommentCreateRequest;
import com.science.platform.modules.interaction.entity.InteractionComment;
import com.science.platform.modules.interaction.mapper.InteractionCommentMapper;
import com.science.platform.modules.interaction.vo.CommentVO;
import com.science.platform.modules.notification.service.NotificationService;
import com.science.platform.modules.system.service.OperationLogService;
import com.science.platform.modules.user.entity.SysUser;
import com.science.platform.modules.user.mapper.SysUserMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 评论。
 *
 * <p>只做一层回复：父评论的父评论视为同一层，避免无限嵌套带来的排序与渲染复杂度。</p>
 */
@Service
public class CommentService {

    private static final String STATUS_VISIBLE = "VISIBLE";
    private static final String STATUS_HIDDEN = "HIDDEN";
    private static final String STATUS_DELETED = "DELETED";

    private final InteractionCommentMapper commentMapper;
    private final SysUserMapper sysUserMapper;
    private final NotificationService notificationService;
    private final OperationLogService operationLogService;
    private final InteractionTargetResolver targetResolver;

    public CommentService(InteractionCommentMapper commentMapper,
                          SysUserMapper sysUserMapper,
                          NotificationService notificationService,
                          OperationLogService operationLogService,
                          InteractionTargetResolver targetResolver) {
        this.commentMapper = commentMapper;
        this.sysUserMapper = sysUserMapper;
        this.notificationService = notificationService;
        this.operationLogService = operationLogService;
        this.targetResolver = targetResolver;
    }

    /**
     * 查询某个目标下的评论（一级评论 + 各自的回复）。
     *
     * @param currentUserId 当前登录用户 ID，可为 null，用于标记「我的评论」
     */
    public IPage<CommentVO> pageComments(String targetType, Long targetId, long page, long size,
                                         Long currentUserId) {
        LambdaQueryWrapper<InteractionComment> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(InteractionComment::getTargetType, targetType)
                .eq(InteractionComment::getTargetId, targetId)
                .eq(InteractionComment::getStatus, STATUS_VISIBLE)
                .isNull(InteractionComment::getParentId)
                .orderByDesc(InteractionComment::getCreatedAt)
                .orderByDesc(InteractionComment::getId);

        Page<InteractionComment> result = commentMapper.selectPage(new Page<>(page, size), wrapper);
        List<CommentVO> roots = toVOs(result.getRecords(), currentUserId);

        // 一次性取回这些一级评论的所有回复
        if (!roots.isEmpty()) {
            List<Long> rootIds = roots.stream().map(CommentVO::getId).toList();
            LambdaQueryWrapper<InteractionComment> replyWrapper = new LambdaQueryWrapper<>();
            replyWrapper.eq(InteractionComment::getTargetType, targetType)
                    .eq(InteractionComment::getTargetId, targetId)
                    .eq(InteractionComment::getStatus, STATUS_VISIBLE)
                    .in(InteractionComment::getParentId, rootIds)
                    .orderByAsc(InteractionComment::getCreatedAt);

            List<InteractionComment> replies = commentMapper.selectList(replyWrapper);
            Map<Long, List<CommentVO>> replyMap = toVOs(replies, currentUserId).stream()
                    .collect(Collectors.groupingBy(CommentVO::getParentId));
            roots.forEach(root -> root.setReplies(
                    replyMap.getOrDefault(root.getId(), Collections.emptyList())));
        }

        Page<CommentVO> voPage = new Page<>(result.getCurrent(), result.getSize(), result.getTotal());
        voPage.setRecords(roots);
        return voPage;
    }

    /**
     * 发表评论或回复。
     */
    @Transactional
    public CommentVO create(CommentCreateRequest request, Long userId,
                            InteractionTargetResolver targetResolver) {
        targetResolver.requirePublicTarget(request.getTargetType(), request.getTargetId());

        Long parentId = request.getParentId();
        // replyTo 记录「实际在回谁」，parentId 记录「归属哪个楼层」，两者必须分开
        InteractionComment replyTo = null;
        if (parentId != null) {
            replyTo = commentMapper.selectById(parentId);
            if (replyTo == null || !STATUS_VISIBLE.equals(replyTo.getStatus())) {
                throw BusinessException.notFound("要回复的评论不存在");
            }
            if (!Objects.equals(replyTo.getTargetType(), request.getTargetType())
                    || !Objects.equals(replyTo.getTargetId(), request.getTargetId())) {
                throw new BusinessException("回复的评论不属于当前内容");
            }
            // 只保留一层：回复的回复挂到同一个根评论下，但 replyTo 仍是直接对象
            if (replyTo.getParentId() != null) {
                parentId = replyTo.getParentId();
            }
        }

        InteractionComment comment = new InteractionComment();
        comment.setUserId(userId);
        comment.setTargetType(request.getTargetType());
        comment.setTargetId(request.getTargetId());
        comment.setParentId(parentId);
        comment.setReplyToCommentId(replyTo == null ? null : replyTo.getId());
        comment.setContent(request.getContent().trim());
        comment.setStatus(STATUS_VISIBLE);
        commentMapper.insert(comment);

        // 通知发给「实际被回复的那条评论」的作者。
        // 注意不能用 parentId 去查——它已经被提升成根评论了，
        // 那样 A → B → C 的对话里通知会发错给 A，B 反而收不到。
        if (replyTo != null && !Objects.equals(replyTo.getUserId(), userId)) {
            SysUser replier = sysUserMapper.selectById(userId);
            String replierName = replier == null ? "有人" : replier.getNickname();
            String preview = comment.getContent();
            if (preview.length() > 40) {
                preview = preview.substring(0, 40) + "…";
            }
            notificationService.send(
                    replyTo.getUserId(),
                    "COMMENT_REPLY",
                    "你的评论收到回复",
                    replierName + " 回复了你的评论：" + preview,
                    request.getTargetType(),
                    request.getTargetId());
        }

        return toVOs(List.of(comment), userId).get(0);
    }

    /**
     * 删除评论：作者本人可删，管理员可删任意评论。
     *
     * <p>用状态位标记为 DELETED 而不是物理删除，保留楼层结构，
     * 也便于后续追查违规内容。</p>
     *
     * @param operatorId 操作人 ID
     * @param isAdmin    操作人是否具备管理权限
     */
    @Transactional
    public void delete(Long id, Long operatorId, boolean isAdmin) {
        InteractionComment comment = commentMapper.selectById(id);
        if (comment == null || STATUS_DELETED.equals(comment.getStatus())) {
            throw BusinessException.notFound("评论不存在");
        }
        if (!isAdmin && !Objects.equals(comment.getUserId(), operatorId)) {
            throw BusinessException.forbidden("只能删除自己的评论");
        }

        LambdaUpdateWrapper<InteractionComment> wrapper = new LambdaUpdateWrapper<>();
        wrapper.eq(InteractionComment::getId, id)
                .set(InteractionComment::getStatus, STATUS_DELETED)
                .set(InteractionComment::getUpdatedAt, LocalDateTime.now());
        commentMapper.update(null, wrapper);

        // 管理员删除属于治理动作，记入操作日志并通知评论作者；用户删自己的评论不记，避免日志噪音
        if (isAdmin) {
            operationLogService.record(operatorId, "COMMENT_DELETE", comment.getTargetType(),
                    comment.getTargetId(),
                    "删除评论 #" + id + "（" + comment.getTargetType() + "#" + comment.getTargetId() + "）");
            notifyCommentAuthor(comment, operatorId, "评论已被删除",
                    "你在%s下发表的评论因不符合社区规范已被管理员删除。");
        }
    }

    /**
     * 管理员隐藏评论（VISIBLE -> HIDDEN）：前台立即隐藏，后续可恢复显示。
     */
    @Transactional
    public void hide(Long id, Long operatorId) {
        InteractionComment comment = commentMapper.selectById(id);
        if (comment == null) {
            throw BusinessException.notFound("评论不存在");
        }
        if (!STATUS_VISIBLE.equals(comment.getStatus())) {
            throw new BusinessException("只有正常状态的评论可以隐藏");
        }

        LambdaUpdateWrapper<InteractionComment> wrapper = new LambdaUpdateWrapper<>();
        wrapper.eq(InteractionComment::getId, id)
                .eq(InteractionComment::getStatus, STATUS_VISIBLE)
                .set(InteractionComment::getStatus, STATUS_HIDDEN)
                .set(InteractionComment::getUpdatedAt, LocalDateTime.now());
        if (commentMapper.update(null, wrapper) == 0) {
            throw BusinessException.conflict("评论状态已变化，请刷新后重试");
        }

        operationLogService.record(operatorId, "COMMENT_HIDE", comment.getTargetType(),
                comment.getTargetId(),
                "隐藏评论 #" + id + "（" + comment.getTargetType() + "#" + comment.getTargetId() + "）");
        notifyCommentAuthor(comment, operatorId, "评论已被隐藏",
                "你在%s下发表的评论已被管理员隐藏，前台暂不展示。");
    }

    /**
     * 管理员批量隐藏正常状态评论，自动跳过非 VISIBLE 项，返回实际隐藏条数。
     */
    @Transactional
    public int batchHide(List<Long> ids, Long operatorId) {
        List<Long> distinctIds = ids.stream().filter(Objects::nonNull).distinct().toList();
        if (distinctIds.isEmpty()) {
            return 0;
        }
        List<InteractionComment> comments = commentMapper.selectBatchIds(distinctIds);
        int affected = 0;
        LocalDateTime now = LocalDateTime.now();
        for (InteractionComment comment : comments) {
            if (!STATUS_VISIBLE.equals(comment.getStatus())) {
                continue;
            }
            LambdaUpdateWrapper<InteractionComment> wrapper = new LambdaUpdateWrapper<>();
            wrapper.eq(InteractionComment::getId, comment.getId())
                    .eq(InteractionComment::getStatus, STATUS_VISIBLE)
                    .set(InteractionComment::getStatus, STATUS_HIDDEN)
                    .set(InteractionComment::getUpdatedAt, now);
            if (commentMapper.update(null, wrapper) > 0) {
                affected++;
                operationLogService.record(operatorId, "COMMENT_HIDE", comment.getTargetType(),
                        comment.getTargetId(),
                        "批量隐藏评论 #" + comment.getId()
                                + "（" + comment.getTargetType() + "#" + comment.getTargetId() + "）");
                notifyCommentAuthor(comment, operatorId, "评论已被隐藏",
                        "你在%s下发表的评论已被管理员隐藏，前台暂不展示。");
            }
        }
        return affected;
    }

    /**
     * 管理员批量删除未删除评论，自动跳过已 DELETED 项，返回实际删除条数。
     */
    @Transactional
    public int batchDelete(List<Long> ids, Long operatorId) {
        List<Long> distinctIds = ids.stream().filter(Objects::nonNull).distinct().toList();
        if (distinctIds.isEmpty()) {
            return 0;
        }
        List<InteractionComment> comments = commentMapper.selectBatchIds(distinctIds);
        int affected = 0;
        LocalDateTime now = LocalDateTime.now();
        for (InteractionComment comment : comments) {
            if (STATUS_DELETED.equals(comment.getStatus())) {
                continue;
            }
            LambdaUpdateWrapper<InteractionComment> wrapper = new LambdaUpdateWrapper<>();
            wrapper.eq(InteractionComment::getId, comment.getId())
                    .ne(InteractionComment::getStatus, STATUS_DELETED)
                    .set(InteractionComment::getStatus, STATUS_DELETED)
                    .set(InteractionComment::getUpdatedAt, now);
            if (commentMapper.update(null, wrapper) > 0) {
                affected++;
                operationLogService.record(operatorId, "COMMENT_DELETE", comment.getTargetType(),
                        comment.getTargetId(),
                        "批量删除评论 #" + comment.getId()
                                + "（" + comment.getTargetType() + "#" + comment.getTargetId() + "）");
                notifyCommentAuthor(comment, operatorId, "评论已被删除",
                        "你在%s下发表的评论因不符合社区规范已被管理员删除。");
            }
        }
        return affected;
    }

    private void notifyCommentAuthor(InteractionComment comment, Long operatorId,
                                     String title, String contentTemplate) {
        if (comment.getUserId() == null || Objects.equals(comment.getUserId(), operatorId)) {
            return;
        }
        String targetTitle = targetResolver.titleOf(comment.getTargetType(), comment.getTargetId());
        String targetDesc = "《" + targetTitle + "》";
        notificationService.send(
                comment.getUserId(),
                "SYSTEM",
                title,
                String.format(contentTemplate, targetDesc),
                comment.getTargetType(),
                comment.getTargetId());
    }

    /**
     * 管理员恢复显示已隐藏评论（HIDDEN -> VISIBLE）。
     */
    @Transactional
    public void restore(Long id, Long operatorId) {
        InteractionComment comment = commentMapper.selectById(id);
        if (comment == null) {
            throw BusinessException.notFound("评论不存在");
        }
        if (!STATUS_HIDDEN.equals(comment.getStatus())) {
            throw new BusinessException("只有已隐藏的评论可以恢复显示");
        }

        LambdaUpdateWrapper<InteractionComment> wrapper = new LambdaUpdateWrapper<>();
        wrapper.eq(InteractionComment::getId, id)
                .eq(InteractionComment::getStatus, STATUS_HIDDEN)
                .set(InteractionComment::getStatus, STATUS_VISIBLE)
                .set(InteractionComment::getUpdatedAt, LocalDateTime.now());
        if (commentMapper.update(null, wrapper) == 0) {
            throw BusinessException.conflict("评论状态已变化，请刷新后重试");
        }

        operationLogService.record(operatorId, "COMMENT_RESTORE", comment.getTargetType(),
                comment.getTargetId(),
                "恢复显示评论 #" + id + "（" + comment.getTargetType() + "#" + comment.getTargetId() + "）");
    }

    private List<CommentVO> toVOs(List<InteractionComment> comments, Long currentUserId) {
        if (comments.isEmpty()) {
            return Collections.emptyList();
        }
        Set<Long> userIds = comments.stream()
                .map(InteractionComment::getUserId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, SysUser> users = userIds.isEmpty()
                ? Collections.emptyMap()
                : sysUserMapper.selectBatchIds(userIds).stream()
                        .collect(Collectors.toMap(SysUser::getId, u -> u));

        // 一次性把「被回复评论」的作者查出来，避免逐条查询
        Map<Long, InteractionComment> replyToComments = loadReplyTargets(comments);
        Set<Long> replyToUserIds = replyToComments.values().stream()
                .map(InteractionComment::getUserId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        replyToUserIds.removeAll(users.keySet());
        if (!replyToUserIds.isEmpty()) {
            sysUserMapper.selectBatchIds(replyToUserIds)
                    .forEach(u -> users.put(u.getId(), u));
        }

        return comments.stream().map(comment -> {
            CommentVO vo = new CommentVO();
            vo.setId(comment.getId());
            vo.setUserId(comment.getUserId());
            vo.setParentId(comment.getParentId());
            vo.setReplyToCommentId(comment.getReplyToCommentId());
            vo.setContent(comment.getContent());
            vo.setStatus(comment.getStatus());
            vo.setCreatedAt(comment.getCreatedAt());
            vo.setMine(currentUserId != null && Objects.equals(currentUserId, comment.getUserId()));
            SysUser user = users.get(comment.getUserId());
            if (user != null) {
                vo.setUserName(user.getNickname());
                vo.setUserAvatar(user.getAvatar());
            }
            // 前端用它渲染「回复 @某人」
            InteractionComment replyTo = comment.getReplyToCommentId() == null
                    ? null
                    : replyToComments.get(comment.getReplyToCommentId());
            if (replyTo != null) {
                SysUser replyToUser = users.get(replyTo.getUserId());
                if (replyToUser != null) {
                    vo.setReplyToUserName(replyToUser.getNickname());
                }
            }
            return vo;
        }).toList();
    }

    /**
     * 批量加载被回复的评论，供展示「回复 @某人」使用。
     */
    private Map<Long, InteractionComment> loadReplyTargets(List<InteractionComment> comments) {
        Set<Long> ids = comments.stream()
                .map(InteractionComment::getReplyToCommentId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        if (ids.isEmpty()) {
            return Collections.emptyMap();
        }
        return commentMapper.selectBatchIds(ids).stream()
                .collect(Collectors.toMap(InteractionComment::getId, c -> c));
    }
}
