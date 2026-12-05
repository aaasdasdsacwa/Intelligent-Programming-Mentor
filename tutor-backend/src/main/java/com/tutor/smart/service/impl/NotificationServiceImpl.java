package com.tutor.smart.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.tutor.smart.mapper.NotificationMapper;
import com.tutor.smart.model.entity.Notification;
import com.tutor.smart.model.vo.NotificationVO;
import com.tutor.smart.service.NotificationService;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * 站内通知服务实现（阶段7）
 */
@Service
@Slf4j
public class NotificationServiceImpl implements NotificationService {

    /** 标题超长会撑破列表布局，入库前截断 */
    private static final int TITLE_MAX = 100;

    @Autowired
    private NotificationMapper notificationMapper;

    @Override
    public Long push(Long userId, String type, String title, String content, String link) {
        if (userId == null || StringUtils.isBlank(title)) {
            return null;
        }
        Notification entity = new Notification();
        entity.setUserId(userId);
        entity.setType(StringUtils.isBlank(type) ? TYPE_SYSTEM : type);
        entity.setTitle(title.length() > TITLE_MAX ? title.substring(0, TITLE_MAX) : title);
        entity.setContent(content);
        entity.setLink(link);
        entity.setIsRead(0);
        notificationMapper.insert(entity);
        return entity.getId();
    }

    @Override
    public List<NotificationVO> list(Long userId, boolean onlyUnread, int limit) {
        if (userId == null) {
            return List.of();
        }
        QueryWrapper<Notification> wrapper = new QueryWrapper<>();
        wrapper.eq("user_id", userId);
        if (onlyUnread) {
            wrapper.eq("is_read", 0);
        }
        wrapper.orderByDesc("create_time").last("LIMIT " + Math.max(1, Math.min(limit, 200)));

        List<Notification> rows = notificationMapper.selectList(wrapper);
        List<NotificationVO> result = new ArrayList<>();
        for (Notification row : rows) {
            NotificationVO vo = new NotificationVO();
            BeanUtils.copyProperties(row, vo);
            result.add(vo);
        }
        return result;
    }

    @Override
    public long countUnread(Long userId) {
        if (userId == null) {
            return 0L;
        }
        return notificationMapper.selectCount(new QueryWrapper<Notification>()
                .eq("user_id", userId).eq("is_read", 0));
    }

    @Override
    public boolean markRead(Long userId, Long id) {
        if (userId == null || id == null) {
            return false;
        }
        UpdateWrapper<Notification> wrapper = new UpdateWrapper<>();
        wrapper.eq("id", id).eq("user_id", userId).set("is_read", 1);
        return notificationMapper.update(null, wrapper) > 0;
    }

    @Override
    public int markAllRead(Long userId) {
        if (userId == null) {
            return 0;
        }
        UpdateWrapper<Notification> wrapper = new UpdateWrapper<>();
        wrapper.eq("user_id", userId).eq("is_read", 0).set("is_read", 1);
        return notificationMapper.update(null, wrapper);
    }

    @Override
    public boolean delete(Long userId, Long id) {
        if (userId == null || id == null) {
            return false;
        }
        return notificationMapper.delete(new QueryWrapper<Notification>()
                .eq("id", id).eq("user_id", userId)) > 0;
    }
}
