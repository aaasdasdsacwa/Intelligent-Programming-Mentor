package com.tutor.smart.model.vo;

import lombok.Data;

/**
 * 客观题库浏览 VO（选择/判断/简答，含答案与解析——题库中心学习用）
 */
@Data
public class BankQuestionVO {

    private Long id;

    /** java / python / cpp / go / javascript */
    private String language;

    private String theme;

    private String themeName;

    /** choice 选择 / judge 判断 / short_answer 简答 */
    private String type;

    private String difficulty;

    private String stem;

    private String optionA;

    private String optionB;

    private String optionC;

    private String optionD;

    /** 选择 A-D / 判断 T-F / 简答参考答案要点 */
    private String correctAnswer;

    private String analysis;

    private String knowledgeTag;
}
