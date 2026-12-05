package com.tutor.smart.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.tutor.smart.common.BusinessException;
import com.tutor.smart.common.ErrorCode;
import com.tutor.smart.mapper.AiChatMessageMapper;
import com.tutor.smart.mapper.AiChatSessionMapper;
import com.tutor.smart.model.entity.AiChatMessage;
import com.tutor.smart.model.entity.AiChatSession;
import com.tutor.smart.model.vo.ChatMessageVO;
import com.tutor.smart.model.vo.ChatSessionVO;
import com.tutor.smart.service.AiChatService;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.UserMessage;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * AI 会话与消息持久化服务实现类
 */
@Service
@Slf4j
public class AiChatServiceImpl implements AiChatService {

    /** 会话标题截断长度 */
    private static final int TITLE_MAX_LENGTH = 30;

    @Autowired
    private AiChatSessionMapper sessionMapper;

    @Autowired
    private AiChatMessageMapper messageMapper;

    @Override
    public AiChatSession getOrCreateSession(Long userId, Long sessionId, String sessionType, String tutorMode,
                                            Long problemId, Long knowledgePointId, String firstMessage) {
        if (sessionId != null && sessionId > 0) {
            AiChatSession existing = sessionMapper.selectById(sessionId);
            // 越权或已删除的会话不报错，静默新建，避免打断用户正在进行的提问
            if (existing != null && existing.getUserId().equals(userId)) {
                return existing;
            }
            log.warn("会话 {} 不属于用户 {} 或已删除，改为新建会话", sessionId, userId);
        }

        AiChatSession session = new AiChatSession();
        session.setUserId(userId);
        session.setSessionType(StringUtils.isBlank(sessionType) ? TYPE_GENERAL : sessionType);
        session.setTutorMode(tutorMode);
        session.setProblemId(problemId);
        session.setKnowledgePointId(knowledgePointId);
        session.setTitle(buildTitle(firstMessage));
        session.setLastActiveTime(LocalDateTime.now());
        sessionMapper.insert(session);
        return session;
    }

    @Override
    public AiChatSession requireOwnedSession(Long userId, Long sessionId) {
        if (sessionId == null || sessionId <= 0) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "会话 id 不合法");
        }
        AiChatSession session = sessionMapper.selectById(sessionId);
        if (session == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND_ERROR, "会话不存在");
        }
        if (!session.getUserId().equals(userId)) {
            throw new BusinessException(ErrorCode.NO_AUTH_ERROR, "无权访问该会话");
        }
        return session;
    }

    @Override
    public List<ChatMessage> loadContext(Long sessionId) {
        List<AiChatMessage> rows = listRecentMessages(sessionId, CONTEXT_MESSAGE_LIMIT);
        List<ChatMessage> messages = new ArrayList<>(rows.size());
        for (AiChatMessage row : rows) {
            if (StringUtils.isBlank(row.getContent())) {
                continue;
            }
            if ("user".equals(row.getRole())) {
                messages.add(UserMessage.from(row.getContent()));
            } else {
                messages.add(AiMessage.from(row.getContent()));
            }
        }
        return messages;
    }

    @Override
    public Long appendMessage(Long sessionId, String role, String content, Integer tokenUsage, Integer hintLevel) {
        if (sessionId == null || StringUtils.isBlank(content)) {
            return null;
        }
        try {
            AiChatMessage message = new AiChatMessage();
            message.setSessionId(sessionId);
            message.setRole(role);
            message.setContent(content);
            message.setTokenUsage(tokenUsage);
            message.setHintLevel(hintLevel);
            messageMapper.insert(message);

            UpdateWrapper<AiChatSession> touch = new UpdateWrapper<>();
            touch.eq("id", sessionId).set("last_active_time", LocalDateTime.now());
            sessionMapper.update(null, touch);
            return message.getId();
        } catch (Exception e) {
            // 消息落库失败不应打断对话本身，与学习行为采集保持一致的兜底策略
            log.warn("AI 消息落库失败, sessionId: {}, role: {}", sessionId, role, e);
            return null;
        }
    }

    @Override
    public List<ChatSessionVO> listSessions(Long userId, String sessionType, Integer limit) {
        QueryWrapper<AiChatSession> wrapper = new QueryWrapper<>();
        wrapper.eq("user_id", userId);
        if (StringUtils.isNotBlank(sessionType)) {
            wrapper.eq("session_type", sessionType);
        }
        wrapper.orderByDesc("last_active_time").orderByDesc("id");
        wrapper.last("LIMIT " + (limit == null || limit <= 0 || limit > 100 ? 50 : limit));
        List<AiChatSession> sessions = sessionMapper.selectList(wrapper);
        if (sessions.isEmpty()) {
            return new ArrayList<>();
        }

        List<Long> sessionIds = sessions.stream().map(AiChatSession::getId).toList();
        Map<Long, Long> countMap = messageMapper.selectList(new QueryWrapper<AiChatMessage>()
                        .select("session_id").in("session_id", sessionIds)).stream()
                .collect(Collectors.groupingBy(AiChatMessage::getSessionId, Collectors.counting()));

        List<ChatSessionVO> voList = new ArrayList<>(sessions.size());
        for (AiChatSession session : sessions) {
            ChatSessionVO vo = new ChatSessionVO();
            vo.setId(session.getId());
            vo.setSessionType(session.getSessionType());
            vo.setTutorMode(session.getTutorMode());
            vo.setTitle(session.getTitle());
            vo.setProblemId(session.getProblemId());
            vo.setLastActiveTime(session.getLastActiveTime());
            vo.setMessageCount(Math.toIntExact(countMap.getOrDefault(session.getId(), 0L)));
            voList.add(vo);
        }
        return voList;
    }

    @Override
    public List<ChatMessageVO> listMessages(Long userId, Long sessionId) {
        requireOwnedSession(userId, sessionId);
        QueryWrapper<AiChatMessage> wrapper = new QueryWrapper<>();
        wrapper.eq("session_id", sessionId).orderByAsc("id");
        return messageMapper.selectList(wrapper).stream().map(row -> {
            ChatMessageVO vo = new ChatMessageVO();
            vo.setId(row.getId());
            vo.setRole(row.getRole());
            vo.setContent(row.getContent());
            vo.setHintLevel(row.getHintLevel());
            vo.setCreateTime(row.getCreateTime());
            return vo;
        }).collect(Collectors.toList());
    }

    @Override
    public void deleteSession(Long userId, Long sessionId) {
        requireOwnedSession(userId, sessionId);
        messageMapper.delete(new QueryWrapper<AiChatMessage>().eq("session_id", sessionId));
        sessionMapper.deleteById(sessionId);
    }

    @Override
    public int countHints(Long sessionId) {
        if (sessionId == null) {
            return 0;
        }
        QueryWrapper<AiChatMessage> wrapper = new QueryWrapper<>();
        wrapper.eq("session_id", sessionId).isNotNull("hint_level");
        return Math.toIntExact(messageMapper.selectCount(wrapper));
    }

    /**
     * 取最近 limit 条消息并还原为时间正序（倒序取再反转，避免全表捞历史长会话）
     */
    private List<AiChatMessage> listRecentMessages(Long sessionId, int limit) {
        if (sessionId == null) {
            return new ArrayList<>();
        }
        QueryWrapper<AiChatMessage> wrapper = new QueryWrapper<>();
        wrapper.eq("session_id", sessionId).orderByDesc("id").last("LIMIT " + limit);
        List<AiChatMessage> rows = messageMapper.selectList(wrapper);
        Collections.reverse(rows);
        return rows;
    }

    private String buildTitle(String firstMessage) {
        if (StringUtils.isBlank(firstMessage)) {
            return "新的对话";
        }
        String clean = firstMessage.trim().replaceAll("\\s+", " ");
        return clean.length() <= TITLE_MAX_LENGTH ? clean : clean.substring(0, TITLE_MAX_LENGTH) + "…";
    }
}
