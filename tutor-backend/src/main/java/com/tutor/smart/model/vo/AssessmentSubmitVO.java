package com.tutor.smart.model.vo;

import lombok.Data;
import java.io.Serializable;

/**
 * 测评提交答案反馈视图
 */
@Data
public class AssessmentSubmitVO implements Serializable {
    private static final long serialVersionUID = 1L;

    private Long recordId;

    /** 本次提交后测评是否完成（最后一题） */
    private Boolean finished;

    private Boolean correct;

    /** 本题得分（简答为 0-100 判分，客观题为满分或 0） */
    private Integer score;

    private String correctAnswer;

    private String analysis;

    /** 简答 AI/降级评语，客观题为 null */
    private String aiReason;
}
