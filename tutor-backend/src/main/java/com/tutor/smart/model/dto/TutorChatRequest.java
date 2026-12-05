package com.tutor.smart.model.dto;

import lombok.Data;
import java.io.Serializable;

/**
 * AI 导师对话请求（阶段6）
 */
@Data
public class TutorChatRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 会话 id，为空则按 mode 新开会话 */
    private Long sessionId;

    /** 本轮提问 */
    private String message;

    /** 导师模式 guide 引导 / explain 讲解 / challenge 挑战 */
    private String mode;

    /** 关联编程题（可空，带上后导师能看到题面） */
    private Long problemId;

    /** 关联知识点（可空，带上后导师围绕该点展开） */
    private Long knowledgePointId;
}
