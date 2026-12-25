package com.science.platform.modules.knowledge.vo;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 文章共同修订者（已采纳知识贡献的提交者汇总）。
 */
@Data
public class ArticleContributorVO {

    private Long userId;

    private String nickname;

    /** 在本文章中被采纳的知识建议次数 */
    private Integer adoptedCount;

    /** 最近一次被采纳时间 */
    private LocalDateTime lastAdoptedAt;
}
