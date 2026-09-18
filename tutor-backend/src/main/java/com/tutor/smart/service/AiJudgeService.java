package com.tutor.smart.service;

import com.tutor.smart.model.entity.AssessmentQuestion;
import com.tutor.smart.model.vo.ThemeResultVO;
import com.tutor.smart.model.vo.UserProfileVO;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.List;

/**
 * AI 判分与评价服务（简答判分 + 能力评价摘要，独立接口便于后续复用）
 */
public interface AiJudgeService {

    /**
     * 简答题 AI 判分（失败自动降级关键词匹配，永不抛异常）
     */
    JudgeResult judgeShortAnswer(AssessmentQuestion question, String studentAnswer);

    /**
     * 生成能力评价摘要（失败自动降级模板文案）
     */
    String generateSummary(UserProfileVO profile, List<ThemeResultVO> themeResults, Integer totalScore);

    /**
     * 判分结果
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    class JudgeResult implements Serializable {
        private static final long serialVersionUID = 1L;

        /** 0-100 */
        private Integer score;

        private String reason;
    }
}
