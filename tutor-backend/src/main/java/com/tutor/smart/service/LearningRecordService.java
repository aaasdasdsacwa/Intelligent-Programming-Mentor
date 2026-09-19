package com.tutor.smart.service;

/**
 * 学习行为采集服务（采集永不阻断业务，阶段5消费重算）
 */
public interface LearningRecordService {

    /**
     * 记录一条学习行为（learn 学习 / practice 练习 / code 编程 / assess 测评）
     */
    void record(Long userId, String recordType, Long knowledgePointId, Long resourceId,
                Long problemId, Integer duration, String content);
}
