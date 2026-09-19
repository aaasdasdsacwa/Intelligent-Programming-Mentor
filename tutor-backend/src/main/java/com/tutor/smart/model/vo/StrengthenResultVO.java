package com.tutor.smart.model.vo;

import lombok.Data;
import java.util.ArrayList;
import java.util.List;

/**
 * 强化训练结果 VO（整组提交后的权威判分汇总 + 知识点掌握度变化）
 */
@Data
public class StrengthenResultVO {

    /** 题目总数 */
    private Integer total;

    /** 答对题数 */
    private Integer correctCount;

    /** 正确率 0-100 */
    private Integer accuracy;

    /** 逐题判分反馈 */
    private List<QuestionFeedback> feedbacks = new ArrayList<>();

    /** 掌握度变化（行为重算后） */
    private List<PointChange> pointChanges = new ArrayList<>();

    @Data
    public static class QuestionFeedback {
        private Long questionId;
        private Boolean correct;
        /** 正确答案展示 */
        private String correctAnswer;
        private String analysis;
    }

    @Data
    public static class PointChange {
        private Long pointId;
        private String pointName;
        private Integer before;
        private Integer after;
    }
}
