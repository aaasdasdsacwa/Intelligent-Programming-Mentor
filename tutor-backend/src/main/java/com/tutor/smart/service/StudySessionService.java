package com.tutor.smart.service;

/**
 * 学习会话服务（进入模块到离开的连续学习段）
 */
public interface StudySessionService {

    /**
     * 开始新会话：自动结算该用户上一未结束会话（end_time+duration），再插入新会话
     *
     * @return 新会话 id
     */
    Long start(Long userId, String sessionType);

    /**
     * 结束当前未结束会话（幂等，无未结束会话时直接返回）
     */
    void end(Long userId);
}
