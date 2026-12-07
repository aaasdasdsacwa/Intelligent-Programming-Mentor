package com.tutor.smart.service.impl;

import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.tutor.smart.common.BusinessException;
import com.tutor.smart.common.ErrorCode;
import com.tutor.smart.mapper.UserProfileMapper;
import com.tutor.smart.model.dto.LearningTarget;
import com.tutor.smart.model.dto.UserProfileSaveRequest;
import com.tutor.smart.model.entity.UserProfile;
import com.tutor.smart.model.enums.AssessmentLanguage;
import com.tutor.smart.model.vo.UserProfileVO;
import com.tutor.smart.service.UserProfileService;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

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

        List<LearningTarget> targets = request.getLearningTargets();
        String direction = request.getTargetDirection();
        String language = request.getPreferredLanguage();
        if (targets != null) {
            LearningTarget active = normalizeTarget(new LearningTarget(language, direction));
            targets = targets.stream().map(this::normalizeTarget).distinct().toList();
            if (!targets.contains(active)) {
                throw new BusinessException(ErrorCode.PARAMS_ERROR, "请选择已添加的学习目标作为当前目标");
            }
            language = active.getLanguage();
            direction = active.getDirection();
        }

        UserProfile profile = existing == null ? new UserProfile() : existing;
        profile.setUserId(userId);
        profile.setTargetDirection(direction);
        profile.setPreferredLanguage(language);
        profile.setCurrentLevel(StringUtils.defaultIfBlank(request.getCurrentLevel(), "beginner"));
        profile.setLearningGoal(request.getLearningGoal());
        profile.setWeeklyStudyHours(request.getWeeklyStudyHours());
        profile.setBio(request.getBio());
        if (targets != null) {
            profile.setLearningTargetsJson(JSONUtil.toJsonStr(targets));
        }
        return this.saveOrUpdate(profile);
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
        LinkedHashSet<LearningTarget> targets = new LinkedHashSet<>();
        if (StringUtils.isNotBlank(profile.getTargetDirection())) {
            AssessmentLanguage.find(profile.getPreferredLanguage())
                    .ifPresent(language -> targets.add(new LearningTarget(language.getName(), profile.getTargetDirection())));
        }
        if (StringUtils.isNotBlank(profile.getLearningTargetsJson())) {
            targets.addAll(JSONUtil.toList(profile.getLearningTargetsJson(), LearningTarget.class));
        }
        vo.setLearningTargets(new ArrayList<>(targets));
        return vo;
    }

    private LearningTarget normalizeTarget(LearningTarget target) {
        if (target == null || StringUtils.isBlank(target.getDirection()) || target.getDirection().trim().length() > 50) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "学习方向需要填写 1 到 50 个字符");
        }
        AssessmentLanguage language = AssessmentLanguage.find(target.getLanguage())
                .orElseThrow(() -> new BusinessException(ErrorCode.PARAMS_ERROR, "请选择支持的编程语言"));
        return new LearningTarget(language.getName(), target.getDirection().trim());
    }
}
