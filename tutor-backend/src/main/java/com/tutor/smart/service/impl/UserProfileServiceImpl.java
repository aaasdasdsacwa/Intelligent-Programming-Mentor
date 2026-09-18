package com.tutor.smart.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.tutor.smart.common.BusinessException;
import com.tutor.smart.common.ErrorCode;
import com.tutor.smart.mapper.UserProfileMapper;
import com.tutor.smart.model.dto.UserProfileSaveRequest;
import com.tutor.smart.model.entity.UserProfile;
import com.tutor.smart.model.vo.UserProfileVO;
import com.tutor.smart.service.UserProfileService;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;

/**
 * 用户学习画像服务实现类
 */
@Service
@Slf4j
public class UserProfileServiceImpl extends ServiceImpl<UserProfileMapper, UserProfile> implements UserProfileService {

    /** 合法水平枚举 */
    private static final String[] VALID_LEVELS = {"beginner", "intermediate", "advanced"};

    @Override
    public boolean saveOrUpdateProfile(UserProfileSaveRequest request, Long userId) {
        // 1. 水平枚举校验
        if (StringUtils.isNotBlank(request.getCurrentLevel())) {
            boolean valid = false;
            for (String level : VALID_LEVELS) {
                if (level.equals(request.getCurrentLevel())) {
                    valid = true;
                    break;
                }
            }
            if (!valid) {
                throw new BusinessException(ErrorCode.PARAMS_ERROR, "当前水平取值不合法（beginner/intermediate/advanced）");
            }
        }

        // 2. 按 user_id 查询，有则更新无则插入
        QueryWrapper<UserProfile> queryWrapper = new QueryWrapper<>();
        queryWrapper.eq("user_id", userId);
        UserProfile existing = this.baseMapper.selectOne(queryWrapper);

        if (existing != null) {
            existing.setTargetDirection(request.getTargetDirection());
            existing.setCurrentLevel(request.getCurrentLevel());
            existing.setPreferredLanguage(request.getPreferredLanguage());
            existing.setLearningGoal(request.getLearningGoal());
            existing.setWeeklyStudyHours(request.getWeeklyStudyHours());
            existing.setBio(request.getBio());
            return this.updateById(existing);
        }

        UserProfile profile = new UserProfile();
        profile.setUserId(userId);
        profile.setTargetDirection(request.getTargetDirection());
        profile.setCurrentLevel(StringUtils.isBlank(request.getCurrentLevel()) ? "beginner" : request.getCurrentLevel());
        profile.setPreferredLanguage(request.getPreferredLanguage());
        profile.setLearningGoal(request.getLearningGoal());
        profile.setWeeklyStudyHours(request.getWeeklyStudyHours());
        profile.setBio(request.getBio());
        return this.save(profile);
    }

    @Override
    public UserProfileVO getProfileVO(Long userId) {
        QueryWrapper<UserProfile> queryWrapper = new QueryWrapper<>();
        queryWrapper.eq("user_id", userId);
        UserProfile profile = this.baseMapper.selectOne(queryWrapper);
        if (profile == null) {
            return null;
        }
        UserProfileVO vo = new UserProfileVO();
        BeanUtils.copyProperties(profile, vo);
        return vo;
    }
}
