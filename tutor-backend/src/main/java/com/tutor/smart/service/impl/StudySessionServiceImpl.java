package com.tutor.smart.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.tutor.smart.mapper.StudySessionMapper;
import com.tutor.smart.model.entity.StudySession;
import com.tutor.smart.service.StudySessionService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 学习会话服务实现类
 * 约定：同用户同时最多一条未结束会话，start 时自动结算上一条
 */
@Service
@Slf4j
public class StudySessionServiceImpl extends ServiceImpl<StudySessionMapper, StudySession> implements StudySessionService {

    @Override
    public Long start(Long userId, String sessionType) {
        // 1. 结算该用户上一未结束会话（多标签页 last-write-wins）
        settleOpenSessions(userId);

        // 2. 插入新会话
        StudySession session = new StudySession();
        session.setUserId(userId);
        session.setSessionType(sessionType);
        session.setStartTime(LocalDateTime.now());
        baseMapper.insert(session);
        return session.getId();
    }

    @Override
    public void end(Long userId) {
        settleOpenSessions(userId);
    }

    /**
     * 结算用户所有未结束会话（end_time + duration）
     */
    private void settleOpenSessions(Long userId) {
        try {
            List<StudySession> openSessions = baseMapper.selectList(new QueryWrapper<StudySession>()
                    .eq("user_id", userId).isNull("end_time"));
            LocalDateTime now = LocalDateTime.now();
            for (StudySession s : openSessions) {
                s.setEndTime(now);
                s.setDuration((int) Math.max(1, Duration.between(s.getStartTime(), now).getSeconds()));
                baseMapper.updateById(s);
            }
        } catch (Exception e) {
            log.error("学习会话结算失败, userId: {}", userId, e);
        }
    }
}
