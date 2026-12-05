package com.tutor.smart.model.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 错题本实体（阶段5：编程题 WA 与客观题答错统一沉淀）
 */
@Data
@TableName("wrong_question")
public class WrongQuestion implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    /** code 编程题 / objective 客观题 */
    private String questionType;

    /** 题目 id（按 question_type 指向 problem.id 或 assessment_question.id） */
    private Long problemId;

    /** 错误次数 */
    private Integer wrongCount;

    /** 最近错误时间 */
    private LocalDateTime lastWrongTime;

    /** 0 未掌握 / 1 已掌握 / 2 已加强 */
    private Integer masteryStatus;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    @TableLogic
    private Integer isDeleted;
}
