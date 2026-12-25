package com.science.platform.modules.system.vo;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 知识共创贡献榜条目。
 */
@Data
public class ContributorRankVO {

    private Long userId;

    private String nickname;

    private String bio;

    /** 累计被采纳的知识建议条数 */
    private Integer adoptedCount;

    /** 最近一次被采纳时间 */
    private LocalDateTime latestAdoptedAt;
}
