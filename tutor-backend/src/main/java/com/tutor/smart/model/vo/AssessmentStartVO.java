package com.tutor.smart.model.vo;

import lombok.Data;
import java.io.Serializable;

/**
 * 测评开始/恢复视图
 */
@Data
public class AssessmentStartVO implements Serializable {
    private static final long serialVersionUID = 1L;

    private Long recordId;

    private Long assessmentId;

    private String title;

    /** 总题数（8 主题 × 4 题 = 32） */
    private Integer totalQuestions;

    /** 已答题数（中断恢复时 > 0） */
    private Integer answeredCount;

    /** 是否为恢复会话 */
    private Boolean resume;
}
