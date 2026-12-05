package com.tutor.smart.model.dto;

import lombok.Data;

import java.io.Serializable;

/**
 * AI 问答请求入参
 */
@Data
public class QaRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 提问内容
     */
    private String question;

    /**
     * 会话 id（阶段6）：为空则新开一轮会话，否则在该会话内续接上下文
     */
    private Long sessionId;
}
