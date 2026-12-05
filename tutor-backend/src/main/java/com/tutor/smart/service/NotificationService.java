package com.tutor.smart.service;

import com.tutor.smart.model.vo.NotificationVO;

import java.util.List;

/**
 * 站内通知服务（阶段7）
 */
public interface NotificationService {

    String TYPE_SYSTEM = "system";
    String TYPE_LEARNING = "learning";
    String TYPE_ACHIEVEMENT = "achievement";

    /**
     * 推送一条通知。业务侧调用点均在 try/catch 内，推送失败不应影响主流程
     *
     * @param link 点击后跳转的前端路由，可为空
     * @return 通知 id
     */
    Long push(Long userId, String type, String title, String content, String link);

    /**
     * 通知列表，按时间倒序
     *
     * @param onlyUnread 仅看未读
     * @param limit      条数上限
     */
    List<NotificationVO> list(Long userId, boolean onlyUnread, int limit);

    /** 未读数量 */
    long countUnread(Long userId);

    /** 标记单条已读，非本人的通知直接忽略 */
    boolean markRead(Long userId, Long id);

    /** 全部标记已读，返回影响条数 */
    int markAllRead(Long userId);

    /** 删除单条（逻辑删除） */
    boolean delete(Long userId, Long id);
}
