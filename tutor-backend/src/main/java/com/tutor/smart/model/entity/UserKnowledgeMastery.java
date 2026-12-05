package com.tutor.smart.model.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 用户知识点掌握度实体（系统核心表）
 */
@Data
@TableName("user_knowledge_mastery")
public class UserKnowledgeMastery implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private Long knowledgePointId;

    /** 掌握度 0-100（最近一次测评折算；阶段5起行为增量重算） */
    private Integer masteryLevel;

    private Integer correctCount;

    private Integer wrongCount;

    private LocalDateTime lastLearnTime;

    private LocalDateTime lastPracticeTime;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    @TableLogic
    private Integer isDeleted;
}
