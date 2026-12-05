package com.tutor.smart.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.tutor.smart.common.BusinessException;
import com.tutor.smart.common.ErrorCode;
import com.tutor.smart.mapper.CourseMapper;
import com.tutor.smart.mapper.KnowledgePointMapper;
import com.tutor.smart.mapper.LearningResourceMapper;
import com.tutor.smart.mapper.ProblemMapper;
import com.tutor.smart.mapper.UserFavoriteMapper;
import com.tutor.smart.model.entity.Course;
import com.tutor.smart.model.entity.KnowledgePoint;
import com.tutor.smart.model.entity.LearningResource;
import com.tutor.smart.model.entity.Problem;
import com.tutor.smart.model.entity.UserFavorite;
import com.tutor.smart.model.vo.FavoriteVO;
import com.tutor.smart.service.FavoriteService;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * 收藏服务实现（阶段7）
 */
@Service
@Slf4j
public class FavoriteServiceImpl implements FavoriteService {

    private static final Set<String> SUPPORTED_TYPES =
            Set.of(TYPE_PROBLEM, TYPE_COURSE, TYPE_RESOURCE, TYPE_KNOWLEDGE_POINT);

    private static final String INVALID_TITLE = "（已失效）";

    @Autowired
    private UserFavoriteMapper userFavoriteMapper;

    @Autowired
    private ProblemMapper problemMapper;

    @Autowired
    private CourseMapper courseMapper;

    @Autowired
    private LearningResourceMapper learningResourceMapper;

    @Autowired
    private KnowledgePointMapper knowledgePointMapper;

    @Override
    public boolean toggle(Long userId, String targetType, Long targetId, String remark) {
        validate(userId, targetType, targetId);

        UserFavorite existing = userFavoriteMapper.selectOne(ownerWrapper(userId, targetType, targetId).last("LIMIT 1"));
        if (existing != null) {
            // 物理删除：唯一键不允许软删行占位，详见 UserFavorite 类注释
            userFavoriteMapper.delete(ownerWrapper(userId, targetType, targetId));
            return false;
        }

        UserFavorite entity = new UserFavorite();
        entity.setUserId(userId);
        entity.setTargetType(targetType);
        entity.setTargetId(targetId);
        entity.setRemark(remark);
        entity.setIsDeleted(0);
        userFavoriteMapper.insert(entity);
        return true;
    }

    @Override
    public boolean isFavorite(Long userId, String targetType, Long targetId) {
        if (userId == null || StringUtils.isBlank(targetType) || targetId == null) {
            return false;
        }
        return userFavoriteMapper.selectCount(ownerWrapper(userId, targetType, targetId)) > 0;
    }

    @Override
    public List<FavoriteVO> list(Long userId, String targetType) {
        if (userId == null) {
            return List.of();
        }
        QueryWrapper<UserFavorite> wrapper = new QueryWrapper<>();
        wrapper.eq("user_id", userId);
        if (StringUtils.isNotBlank(targetType)) {
            wrapper.eq("target_type", targetType);
        }
        wrapper.orderByDesc("create_time");

        List<UserFavorite> rows = userFavoriteMapper.selectList(wrapper);
        List<FavoriteVO> result = new ArrayList<>();
        for (UserFavorite row : rows) {
            FavoriteVO vo = new FavoriteVO();
            vo.setId(row.getId());
            vo.setTargetType(row.getTargetType());
            vo.setTargetId(row.getTargetId());
            vo.setRemark(row.getRemark());
            vo.setCreateTime(row.getCreateTime());
            fillTarget(vo);
            result.add(vo);
        }
        return result;
    }

    @Override
    public long count(Long userId) {
        if (userId == null) {
            return 0L;
        }
        return userFavoriteMapper.selectCount(new QueryWrapper<UserFavorite>().eq("user_id", userId));
    }

    @Override
    public boolean remove(Long userId, Long id) {
        if (userId == null || id == null) {
            return false;
        }
        return userFavoriteMapper.delete(new QueryWrapper<UserFavorite>()
                .eq("id", id).eq("user_id", userId)) > 0;
    }

    /**
     * 按收藏目标类型回填标题、副标题与跳转路由；目标被删除时降级为"已失效"且不给跳转
     */
    private void fillTarget(FavoriteVO vo) {
        Long targetId = vo.getTargetId();
        switch (vo.getTargetType()) {
            case TYPE_PROBLEM -> {
                Problem problem = problemMapper.selectById(targetId);
                if (problem != null) {
                    vo.setTitle(problem.getTitle());
                    vo.setSubTitle(problem.getDifficulty());
                    vo.setLink("/workspace/problems/" + targetId);
                }
            }
            case TYPE_COURSE -> {
                Course course = courseMapper.selectById(targetId);
                if (course != null) {
                    vo.setTitle(course.getTitle());
                    vo.setSubTitle(course.getDifficulty());
                    vo.setLink("/workspace/courses/" + targetId);
                }
            }
            case TYPE_RESOURCE -> {
                LearningResource resource = learningResourceMapper.selectById(targetId);
                if (resource != null) {
                    vo.setTitle(resource.getTitle());
                    vo.setSubTitle(resource.getType());
                    vo.setLink(resource.getUrl());
                }
            }
            case TYPE_KNOWLEDGE_POINT -> {
                KnowledgePoint point = knowledgePointMapper.selectById(targetId);
                if (point != null) {
                    vo.setTitle(point.getName());
                    vo.setSubTitle(point.getDifficulty());
                    vo.setLink("/workspace/knowledge?pointId=" + targetId);
                }
            }
            default -> log.warn("未知收藏类型: {}", vo.getTargetType());
        }
        if (StringUtils.isBlank(vo.getTitle())) {
            vo.setTitle(INVALID_TITLE);
        }
    }

    private void validate(Long userId, String targetType, Long targetId) {
        if (userId == null || targetId == null || StringUtils.isBlank(targetType)) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "收藏参数不完整");
        }
        if (!SUPPORTED_TYPES.contains(targetType)) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "不支持的收藏类型: " + targetType);
        }
    }

    private QueryWrapper<UserFavorite> ownerWrapper(Long userId, String targetType, Long targetId) {
        return new QueryWrapper<UserFavorite>()
                .eq("user_id", userId)
                .eq("target_type", targetType)
                .eq("target_id", targetId);
    }
}
