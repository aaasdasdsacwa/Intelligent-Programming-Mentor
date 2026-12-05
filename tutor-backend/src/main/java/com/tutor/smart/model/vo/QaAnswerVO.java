package com.tutor.smart.model.vo;

import lombok.Data;
import java.io.Serializable;

/**
 * AI 问答回复（阶段6：带回会话 id，前端据此续接多轮上下文）
 */
@Data
public class QaAnswerVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long sessionId;

    private String answer;
}
