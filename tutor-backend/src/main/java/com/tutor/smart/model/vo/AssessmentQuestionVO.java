package com.tutor.smart.model.vo;

import lombok.Data;
import java.io.Serializable;
import java.util.List;

/**
 * 测评题目视图（不返回难度/正确答案/解析，防泄题）
 */
@Data
public class AssessmentQuestionVO implements Serializable {
    private static final long serialVersionUID = 1L;

    private Long questionId;

    private String theme;

    private String themeName;

    /** choice / judge / short_answer */
    private String type;

    private String stem;

    /** choice 为 A-D 选项文案；judge 固定 ["正确","错误"]；short_answer 为 null */
    private List<String> options;

    /** 全局第几题（1 起） */
    private Integer questionIndex;

    private Integer totalCount;

    /** 已答题数（含本题） */
    private Integer answeredCount;

    /** 当前主题已答题数 */
    private Integer themeAnsweredCount;

    /** 当前主题总题数（4） */
    private Integer themeTotalCount;

    /** 本题满分（简答=100，其余 null） */
    private Integer maxScore;
}
