package com.tutor.smart.model.vo;

import lombok.Data;

import java.io.Serializable;

/**
 * 个人中心聚合视图（阶段7：账号 + 画像 + 学习统计 + 收藏/通知计数，一次请求渲染整页）
 */
@Data
public class ProfileCenterVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private UserVO user;

    /** 学习画像，未填写时为 null */
    private UserProfileVO profile;

    /** 复用学习报告的统计口径，避免两处各算一套 */
    private LearningReportVO.StatsVO stats;

    private Long favoriteCount;

    private Long unreadNotificationCount;
}
