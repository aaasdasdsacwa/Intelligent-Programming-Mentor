package com.tutor.smart.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.tutor.smart.model.dto.UserProfileSaveRequest;
import com.tutor.smart.model.entity.UserProfile;
import com.tutor.smart.model.vo.UserProfileVO;

/**
 * 用户学习画像服务
 */
public interface UserProfileService extends IService<UserProfile> {

    /**
     * 保存/更新学习画像（按 user_id，有则改无则插）
     */
    boolean saveOrUpdateProfile(UserProfileSaveRequest request, Long userId);

    /**
     * 查询画像视图（无则返回 null）
     */
    UserProfileVO getProfileVO(Long userId);
}
