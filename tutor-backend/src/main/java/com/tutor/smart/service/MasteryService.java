package com.tutor.smart.service;

import com.tutor.smart.model.dto.AssessmentAnswerItem;
import com.tutor.smart.model.vo.MasteryOverviewVO;

import java.util.List;

/**
 * 知识点掌握度服务（本阶段为测评折算初始化；阶段5起行为增量重算）
 */
public interface MasteryService {

    /**
     * 用户掌握度总览（无数据时懒迁移：由最近一次已完成测评的 answer_json 推导并持久化）
     */
    MasteryOverviewVO getOverview(Long userId);

    /**
     * 由测评答题明细折算知识点掌握度并 upsert（覆盖语义：最近一次测评刷新）
     */
    void writeFromAssessment(Long userId, List<AssessmentAnswerItem> answers);
}
