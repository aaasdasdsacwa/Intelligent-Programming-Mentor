package com.tutor.smart.service;

import com.tutor.smart.model.entity.AiChatSession;
import com.tutor.smart.model.vo.ChatMessageVO;
import com.tutor.smart.model.vo.ChatSessionVO;
import dev.langchain4j.data.message.ChatMessage;

import java.util.List;

/**
 * AI 会话与消息持久化服务（阶段6：替代 Redis tutor:chat_history 的落库方案）
 *
 * <p>通用问答（general）、AI 导师（tutor）、代码诊断（code_review）三类入口共用本服务，
 * 消息即写即存，刷新页面与跨设备都能续上上下文。
 */
public interface AiChatService {

    /** 会话类型：AI 助手悬浮球的通用问答 */
    String TYPE_GENERAL = "general";

    /** 会话类型：AI 导师页（含渐进式提示） */
    String TYPE_TUTOR = "tutor";

    /** 会话类型：代码诊断 */
    String TYPE_CODE_REVIEW = "code_review";

    /** 送入大模型的最大历史消息条数（超出部分只留库不入上下文，控制 token） */
    int CONTEXT_MESSAGE_LIMIT = 20;

    /**
     * 取出会话；sessionId 为空或不属于当前用户时新建一条
     *
     * @param firstMessage 首条提问，用于生成会话标题
     */
    AiChatSession getOrCreateSession(Long userId, Long sessionId, String sessionType, String tutorMode,
                                     Long problemId, Long knowledgePointId, String firstMessage);

    /**
     * 校验会话归属，越权或不存在时抛业务异常
     */
    AiChatSession requireOwnedSession(Long userId, Long sessionId);

    /**
     * 按时间正序装载历史上下文，转为大模型消息（最多 {@link #CONTEXT_MESSAGE_LIMIT} 条）
     */
    List<ChatMessage> loadContext(Long sessionId);

    /**
     * 追加一条消息并刷新会话活跃时间
     *
     * @param hintLevel 渐进式提示层级，普通对话传 null
     * @return 消息 id（写入失败返回 null，调用方不应因此中断对话）
     */
    Long appendMessage(Long sessionId, String role, String content, Integer tokenUsage, Integer hintLevel);

    /**
     * 我的会话列表（按最近活跃倒序）
     *
     * @param sessionType 为空则返回全部类型
     */
    List<ChatSessionVO> listSessions(Long userId, String sessionType, Integer limit);

    /**
     * 会话消息回放（按时间正序）
     */
    List<ChatMessageVO> listMessages(Long userId, Long sessionId);

    /**
     * 删除会话（逻辑删除会话与其全部消息）
     */
    void deleteSession(Long userId, Long sessionId);

    /**
     * 统计会话内指定层级以下的提示条数（渐进式提示定级用）
     */
    int countHints(Long sessionId);
}
