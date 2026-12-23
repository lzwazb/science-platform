package com.science.platform.modules.auth.service;

import com.science.platform.common.exception.BusinessException;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 登录失败防暴力尝试限流器（基于账号维度的内存滑动窗口）。
 *
 * <p>规则：同一账号在 15 分钟滑动窗口内连续登录失败达到 5 次，
 * 临时拒绝登录并返回 HTTP 429 与剩余等待分钟数；登录成功立即清空记录。</p>
 */
@Component
public class LoginRateLimiter {

    public static final int MAX_FAILED_ATTEMPTS = 5;
    public static final Duration WINDOW = Duration.ofMinutes(15);

    private final ConcurrentHashMap<String, Deque<Instant>> attempts = new ConcurrentHashMap<>();

    /**
     * 登录前检查是否已被限流。
     */
    public void checkAllowed(String username) {
        String key = normalize(username);
        if (key.isEmpty()) {
            return;
        }
        Deque<Instant> queue = attempts.get(key);
        if (queue == null) {
            return;
        }
        Instant now = Instant.now();
        synchronized (queue) {
            prune(queue, now);
            if (queue.size() >= MAX_FAILED_ATTEMPTS) {
                Instant oldest = queue.peekFirst();
                long remainSeconds = oldest == null
                        ? WINDOW.toSeconds()
                        : Math.max(1L, Duration.between(now, oldest.plus(WINDOW)).toSeconds());
                long remainMinutes = (remainSeconds + 59) / 60;
                throw BusinessException.tooManyRequests(
                        "密码连续错误次数过多，请 " + remainMinutes + " 分钟后再试");
            }
            if (queue.isEmpty()) {
                attempts.remove(key, queue);
            }
        }
    }

    /**
     * 记录一次密码错误或账号不存在导致的失败。
     */
    public void recordFailure(String username) {
        String key = normalize(username);
        if (key.isEmpty()) {
            return;
        }
        Instant now = Instant.now();
        Deque<Instant> queue = attempts.computeIfAbsent(key, k -> new ArrayDeque<>());
        synchronized (queue) {
            prune(queue, now);
            queue.addLast(now);
        }
    }

    /**
     * 登录成功后立即清空该账号的失败记录。
     */
    public void recordSuccess(String username) {
        String key = normalize(username);
        if (!key.isEmpty()) {
            attempts.remove(key);
        }
    }

    /**
     * 供测试或管理员手工清理单账号限流状态。
     */
    public void clear(String username) {
        recordSuccess(username);
    }

    private void prune(Deque<Instant> queue, Instant now) {
        Instant cutoff = now.minus(WINDOW);
        while (!queue.isEmpty() && queue.peekFirst().isBefore(cutoff)) {
            queue.pollFirst();
        }
    }

    private String normalize(String username) {
        return username == null ? "" : username.trim().toLowerCase(Locale.ROOT);
    }
}
