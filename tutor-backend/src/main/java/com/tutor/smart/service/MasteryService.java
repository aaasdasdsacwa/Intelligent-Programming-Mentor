package com.tutor.smart.service;

import com.tutor.smart.model.dto.AssessmentAnswerItem;
import com.tutor.smart.model.vo.MasteryOverviewVO;

import java.util.List;
import java.util.Map;

/**
 * 知识点掌握度服务（测评折算初始化 + 阶段5行为增量重算）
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

    /**
     * 行为增量重算（阶段5）：消费指定学习行为记录（practice/code），按所属知识点聚合
     * 对错（content 前缀约定：答对：/AC： 计对，答错：/WA：/CE：/RE：/TLE： 计错），
     * EMA 渐进式调整掌握度并累加对错计数；重算后联动路线调整（mastery>=70 节点自动完成）。
     * 调用方（判题/强化训练收尾）需 try/catch 兜底，重算失败不阻断业务。
     *
     * @param recordIds 本次触发产生的行为记录 id 列表（精确消费，同一记录只算一次）
     * @return 各知识点重算后的掌握度（无变化则不在结果中）
     */
    Map<Long, Integer> recalcByBehavior(Long userId, List<Long> recordIds);
}
