package com.tutor.smart.service.impl;

import com.tutor.smart.common.BusinessException;
import com.tutor.smart.common.ErrorCode;
import com.tutor.smart.model.dto.QaRequest;
import com.tutor.smart.model.entity.AiChatSession;
import com.tutor.smart.model.vo.QaAnswerVO;
import com.tutor.smart.model.vo.UserVO;
import com.tutor.smart.service.AiChatService;
import com.tutor.smart.service.QaService;
import com.tutor.smart.service.UserService;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.ChatLanguageModel;
import dev.langchain4j.model.output.Response;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import jakarta.servlet.http.HttpServletRequest;

import java.util.ArrayList;
import java.util.List;

/**
 * AI 智能问答服务实现类（阶段6：上下文由 Redis 迁移至 ai_chat_message 落库）
 */
@Service
@Slf4j
public class QaServiceImpl implements QaService {

    private static final String SYSTEM_PROMPT =
            "你是一位耐心且技术精湛的编程导师，服务于 Java、Python、C++、Go、JavaScript 五种语言的学习者。"
                    + "请针对学生的编程提问给出清晰、有启发性的回答：先讲清原理，再给必要的示例，"
                    + "并在结尾用一句话点出容易踩的坑。回答使用 Markdown 排版。";

    @Autowired
    private UserService userService;

    @Autowired
    private ChatLanguageModel chatModel;

    @Autowired
    private AiChatService aiChatService;

    @Override
    public QaAnswerVO getAnswer(QaRequest qaRequest, HttpServletRequest request) {
        UserVO loginUser = userService.getLoginUser(request);

        String question = qaRequest.getQuestion();
        if (StringUtils.isBlank(question)) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "提问内容不能为空");
        }

        // 1. 定位会话：首次提问新建，后续沿用前端带回的 sessionId
        AiChatSession session = aiChatService.getOrCreateSession(loginUser.getId(), qaRequest.getSessionId(),
                AiChatService.TYPE_GENERAL, null, null, null, question);
        log.info("AI 答疑请求, userId: {}, sessionId: {}, question: {}", loginUser.getId(), session.getId(), question);

        // 2. 系统设定 + 历史上下文（落库的最近 N 条）+ 本轮提问
        List<ChatMessage> messages = new ArrayList<>();
        messages.add(SystemMessage.from(SYSTEM_PROMPT));
        messages.addAll(aiChatService.loadContext(session.getId()));
        messages.add(UserMessage.from(question));

        // 3. 先落用户消息，保证大模型调用失败时提问不丢
        aiChatService.appendMessage(session.getId(), "user", question, null, null);

        String answer;
        Integer tokenUsage = null;
        try {
            Response<AiMessage> aiResponse = chatModel.generate(messages);
            answer = aiResponse.content().text();
            if (aiResponse.tokenUsage() != null) {
                tokenUsage = aiResponse.tokenUsage().totalTokenCount();
            }
        } catch (Exception e) {
            log.error("AI 答疑大模型调用失败, sessionId: {}", session.getId(), e);
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "大模型响应超时，请稍后再试");
        }

        aiChatService.appendMessage(session.getId(), "assistant", answer, tokenUsage, null);

        QaAnswerVO vo = new QaAnswerVO();
        vo.setSessionId(session.getId());
        vo.setAnswer(answer);
        return vo;
    }
}
