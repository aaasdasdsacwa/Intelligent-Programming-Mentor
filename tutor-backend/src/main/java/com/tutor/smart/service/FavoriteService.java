package com.tutor.smart.service;

import com.tutor.smart.model.vo.FavoriteVO;

import java.util.List;

/**
 * 收藏服务（阶段7）
 */
public interface FavoriteService {

    String TYPE_PROBLEM = "problem";
    String TYPE_COURSE = "course";
    String TYPE_RESOURCE = "resource";
    String TYPE_KNOWLEDGE_POINT = "knowledge_point";

    /**
     * 切换收藏状态
     *
     * @return true 表示当前已收藏，false 表示已取消
     */
    boolean toggle(Long userId, String targetType, Long targetId, String remark);

    /** 是否已收藏 */
    boolean isFavorite(Long userId, String targetType, Long targetId);

    /**
     * 收藏列表
     *
     * @param targetType 为空时返回全部类型
     */
    List<FavoriteVO> list(Long userId, String targetType);

    /** 收藏总数 */
    long count(Long userId);

    /** 取消收藏 */
    boolean remove(Long userId, Long id);
}
