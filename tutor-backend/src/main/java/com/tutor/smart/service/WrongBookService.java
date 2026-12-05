package com.tutor.smart.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.tutor.smart.model.vo.WrongQuestionVO;
import com.tutor.smart.model.vo.WrongRetryVO;
import com.tutor.smart.model.vo.WrongRetryQuestionVO;

import java.util.List;

/**
 * 错题本服务（阶段5：编程题 WA 与客观题答错统一沉淀、再练、状态管理）
 */
public interface WrongBookService {

    /**
     * 错题分页（questionType/status 可空，联合题目信息）
     */
    Page<WrongQuestionVO> page(Long userId, String questionType, Integer status, long current, long pageSize);

    /**
     * 记录一次答错（判题钩子/强化训练收尾调用）：upsert 错误次数 +1，状态置 0 未掌握
     */
    void recordWrong(Long userId, String questionType, Long questionId);

    /**
     * 题目已通过（判题 AC 调用）：若在错题本中，状态置 1 已掌握
     */
    void markMasteredByQuestion(Long userId, String questionType, Long questionId);

    /**
     * 强化训练中答对（训练收尾调用）：若在错题本中，状态置 2 已加强
     */
    void markStrengthened(Long userId, String questionType, Long questionId);

    /**
     * 单题再练（仅客观题）：权威判分，更新错题状态（对→2 已加强，错→+1 置 0），
     * 记练习行为并触发掌握度行为重算
     */
    WrongRetryVO retry(Long userId, Long id, String answer);

    /**
     * 再练取题（仅客观题）：完整题干与选项（不含答案，作答后由 retry 判分）
     */
    WrongRetryQuestionVO getRetryQuestion(Long userId, Long id);

    /**
     * 用户手动标记已掌握（状态置 1）
     */
    void markMastered(Long userId, Long id);

    /**
     * 移除错题（逻辑删除）
     */
    void remove(Long userId, List<Long> ids);
}
