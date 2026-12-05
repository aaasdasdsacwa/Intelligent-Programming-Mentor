package com.tutor.smart.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.tutor.smart.mapper.LearningRecordMapper;
import com.tutor.smart.model.entity.LearningRecord;
import com.tutor.smart.service.LearningRecordService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

/**
 * 学习行为采集服务实现类
 * 约定：采集失败只 log 不抛出，绝不阻断主业务流程
 */
@Service
@Slf4j
public class LearningRecordServiceImpl extends ServiceImpl<LearningRecordMapper, LearningRecord> implements LearningRecordService {

    @Override
    public Long record(Long userId, String recordType, Long knowledgePointId, Long resourceId,
                       Long problemId, Integer duration, String content) {
        if (userId == null || recordType == null) {
            return null;
        }
        try {
            LearningRecord record = new LearningRecord();
            record.setUserId(userId);
            record.setRecordType(recordType);
            record.setKnowledgePointId(knowledgePointId);
            record.setResourceId(resourceId);
            record.setProblemId(problemId);
            record.setDuration(duration);
            record.setContent(content);
            record.setRecordTime(LocalDateTime.now());
            baseMapper.insert(record);
            return record.getId();
        } catch (Exception e) {
            log.error("学习行为采集失败, userId: {}, recordType: {}", userId, recordType, e);
            return null;
        }
    }
}
