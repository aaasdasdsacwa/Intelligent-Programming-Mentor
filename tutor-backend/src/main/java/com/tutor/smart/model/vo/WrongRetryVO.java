package com.tutor.smart.model.vo;

import lombok.Data;

/**
 * 错题再练反馈 VO（单题判分结果）
 */
@Data
public class WrongRetryVO {

    /** 是否答对 */
    private Boolean correct;

    /** 正确答案展示 */
    private String correctAnswer;

    /** 答案解析 */
    private String analysis;

    /** 判分理由（简答关键词判分说明） */
    private String reason;

    /** 错题最新状态 0 未掌握 / 2 已加强 */
    private Integer masteryStatus;
}
