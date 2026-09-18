package com.tutor.smart.model.dto;

import lombok.Data;
import java.io.Serializable;

/**
 * 测评提交答案请求体
 */
@Data
public class AssessmentSubmitRequest implements Serializable {
    private static final long serialVersionUID = 1L;

    private Long recordId;

    private Long questionId;

    /** 选择 "A"-"D"；判断 "T"/"F"；简答自由文本 */
    private String answer;
}
