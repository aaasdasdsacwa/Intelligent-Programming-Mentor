package com.tutor.smart.service;

import com.tutor.smart.model.dto.QaRequest;
import com.tutor.smart.model.vo.QaAnswerVO;
import jakarta.servlet.http.HttpServletRequest;

/**
 * AI 智能问答服务接口
 */
public interface QaService {

    /**
     * 获取 AI 答疑回复（阶段6：上下文由 ai_chat_session/ai_chat_message 持久化承载）
     */
    QaAnswerVO getAnswer(QaRequest qaRequest, HttpServletRequest request);
}
