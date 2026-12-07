package com.tutor.smart.service;

import com.tutor.smart.model.dto.StrengthenSubmitRequest;
import com.tutor.smart.model.vo.StrengthenPlanVO;
import com.tutor.smart.model.vo.StrengthenQuestionVO;
import com.tutor.smart.model.vo.StrengthenResultVO;

import java.util.List;

/**
 * 强化训练服务（阶段5：薄弱点/错题驱动出题、权威判分、行为沉淀与掌握度重算）
 */
public interface StrengthenService {

    /**
     * 训练计划：薄弱点（mastery<40）+ 错题统计
     */
    StrengthenPlanVO getPlan(Long userId);

    /**
     * 生成训练题组（含答案，自学即时反馈）：默认薄弱点 ∪ 未掌握客观错题的知识点出题
     */
    List<StrengthenQuestionVO> generate(Long userId, Integer count, List<Long> pointIds);

    /**
     * 整组提交：服务端权威判分 → 练习行为记录 → 错题本更新 → 掌握度行为重算 → 路线联动
     */
    StrengthenResultVO submit(Long userId, StrengthenSubmitRequest request);
}
