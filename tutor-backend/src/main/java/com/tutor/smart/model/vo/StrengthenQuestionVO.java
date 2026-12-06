package com.tutor.smart.model.vo;

import lombok.Data;
import java.util.List;

/**
 * 强化训练题 VO（含答案与解析——自学模式，前端即时反馈；收尾统一服务端权威判分）
 */
@Data
public class StrengthenQuestionVO {

    private Long batchId;

    private Long questionId;

    /** choice/judge/short_answer */
    private String type;

    private String difficulty;

    private String stem;

    /** 选项列表（选择/判断；简答为空） */
    private List<String> options;

    /** 正确答案（选择 A-D / 判断 T-F / 简答参考答案要点） */
    private String correctAnswer;

    /** 答案解析 */
    private String analysis;

    private String themeName;

    /** 关联知识点 */
    private Long pointId;

    private String pointName;
}
