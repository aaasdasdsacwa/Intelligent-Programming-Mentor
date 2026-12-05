package com.tutor.smart.model.dto;

import lombok.Data;
import java.io.Serializable;

/**
 * 测评答题明细项（answer_json 中 answers 数组的元素结构）
 * 由 AssessmentServiceImpl 与 MasteryServiceImpl 共用
 */
@Data
public class AssessmentAnswerItem implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long qid;

    private String theme;

    /** choice / judge / short_answer */
    private String type;

    private String difficulty;

    private String answer;

    private Boolean correct;

    /** 简答题 AI 判分（0-100），客观题为 null */
    private Integer score;

    private String aiReason;
}
