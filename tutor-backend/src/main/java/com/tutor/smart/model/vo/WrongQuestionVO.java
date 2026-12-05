package com.tutor.smart.model.vo;

import lombok.Data;
import java.time.LocalDateTime;

/**
 * 错题本行 VO（question_type=objective 时 title 为题干截断，type 为题型；
 * question_type=code 时 title 为题名，type 为 null）
 */
@Data
public class WrongQuestionVO {

    /** 错题本记录 id */
    private Long id;

    /** code 编程题 / objective 客观题 */
    private String questionType;

    /** 题目 id（指向 problem.id 或 assessment_question.id） */
    private Long questionId;

    /** 题目标题/题干（截断） */
    private String title;

    /** 客观题题型 choice/judge/short_answer（编程题为 null） */
    private String type;

    /** 难度 easy/medium/hard（编程题取 problem.difficulty） */
    private String difficulty;

    /** 错误次数 */
    private Integer wrongCount;

    /** 最近错误时间 */
    private LocalDateTime lastWrongTime;

    /** 0 未掌握 / 1 已掌握 / 2 已加强 */
    private Integer masteryStatus;

    /** 关联知识点 id（客观题取 knowledge_point_id） */
    private Long knowledgePointId;

    /** 知识点展示名（有则返回，前端展示） */
    private String knowledgePointName;
}
