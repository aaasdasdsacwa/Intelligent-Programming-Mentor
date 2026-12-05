package com.tutor.smart.model.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * AI 会话实体（阶段6：替代 Redis tutor:chat_history 的落库方案）
 */
@Data
@TableName("ai_chat_session")
public class AiChatSession implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    /** general 通用问答 / tutor 导师模式 / code_review 代码诊断 */
    private String sessionType;

    /** 导师子模式 guide 引导 / explain 讲解 / challenge 挑战 */
    private String tutorMode;

    /** 会话标题（取首条提问摘要） */
    private String title;

    /** 关联编程题（渐进式提示会话） */
    private Long problemId;

    private Long knowledgePointId;

    /** 最近活跃时间（会话列表排序） */
    private LocalDateTime lastActiveTime;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    @TableLogic
    private Integer isDeleted;
}
