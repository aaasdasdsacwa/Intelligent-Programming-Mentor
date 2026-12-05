package com.tutor.smart.service;

import com.tutor.smart.model.vo.RecommendOverviewVO;

/**
 * 个性化推荐服务（掌握度驱动的三合一推荐：薄弱知识点/资源/课程/编程题）
 */
public interface RecommendationService {

    /**
     * 推荐总览：薄弱知识点 Top5 + 各自学习资源/课程章节/匹配编程题 + 推荐课程
     */
    RecommendOverviewVO getOverview(Long userId);
}
