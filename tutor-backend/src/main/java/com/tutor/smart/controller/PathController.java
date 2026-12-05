package com.tutor.smart.controller;

import com.tutor.smart.common.BaseResponse;
import com.tutor.smart.common.BusinessException;
import com.tutor.smart.common.ErrorCode;
import com.tutor.smart.common.ResultUtils;
import com.tutor.smart.model.dto.PathGenerateRequest;
import com.tutor.smart.model.entity.LearningPath;
import com.tutor.smart.model.entity.PathNode;
import com.tutor.smart.model.vo.AdjustmentRecordVO;
import com.tutor.smart.model.vo.PathVO;
import com.tutor.smart.model.vo.UserProfileVO;
import com.tutor.smart.service.LearningPathService;
import com.tutor.smart.service.UserProfileService;
import com.tutor.smart.service.UserService;
import jakarta.servlet.http.HttpServletRequest;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 学习路径规划控制器
 */
@RestController
@RequestMapping("/path")
public class PathController {

    @Autowired
    private LearningPathService learningPathService;

    @Autowired
    private UserService userService;

    @Autowired
    private UserProfileService userProfileService;

    @GetMapping("/node/detail")
    public BaseResponse<String> getNodeDetail(@RequestParam("nodeId") Long nodeId, HttpServletRequest request) {
        Long userId = userService.getLoginUser(request).getId();
        String detail = learningPathService.getNodeDetail(nodeId, userId);
        return ResultUtils.success(detail);
    }

    /**
     * 智能生成学习路径（同事务归档旧 active 路线）
     */
    @PostMapping("/generate")
    public BaseResponse<Long> generatePath(@RequestBody PathGenerateRequest generateRequest, HttpServletRequest request) {
        if (generateRequest == null) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR);
        }
        long pathId = learningPathService.generateLearningPath(generateRequest, request);
        return ResultUtils.success(pathId, "智能学习路径生成成功");
    }

    /**
     * 我的 active 路线（含节点、关联知识点与掌握度），无路线时 data=null
     */
    @GetMapping("/my")
    public BaseResponse<PathVO> getMyPath(HttpServletRequest request) {
        Long userId = userService.getLoginUser(request).getId();
        return ResultUtils.success(learningPathService.getMyActivePath(userId));
    }

    /**
     * 按学习画像重新生成路线（知识树模板，旧路线归档；语言/方向取自能力评估画像）
     */
    @PostMapping("/regenerate")
    public BaseResponse<Long> regenerate(HttpServletRequest request) {
        Long userId = userService.getLoginUser(request).getId();
        UserProfileVO profile = userProfileService.getProfileVO(userId);
        if (profile == null || StringUtils.isBlank(profile.getPreferredLanguage())) {
            throw new BusinessException(ErrorCode.OPERATION_ERROR, "请先在能力评估中完善学习信息");
        }
        long pathId = learningPathService.generateTemplatePath(userId,
                profile.getPreferredLanguage(),
                StringUtils.defaultIfBlank(profile.getTargetDirection(), "综合学习"));
        return ResultUtils.success(pathId, "路线已按你的学习画像重新生成");
    }

    /**
     * 路线的调整记录（按时间倒序）
     */
    @GetMapping("/adjustments")
    public BaseResponse<List<AdjustmentRecordVO>> listAdjustments(@RequestParam("pathId") Long pathId, HttpServletRequest request) {
        if (pathId == null || pathId <= 0) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR);
        }
        Long userId = userService.getLoginUser(request).getId();
        return ResultUtils.success(learningPathService.listAdjustments(pathId, userId));
    }

    /**
     * 获取学习路径下的节点列表
     */
    @GetMapping("/nodes")
    public BaseResponse<List<PathNode>> getPathNodes(@RequestParam("pathId") long pathId, HttpServletRequest request) {
        if (pathId <= 0) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR);
        }
        Long userId = userService.getLoginUser(request).getId();
        LearningPath path = learningPathService.getById(pathId);
        if (path == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND_ERROR, "学习路线不存在");
        }
        if (!userId.equals(path.getUserId())) {
            throw new BusinessException(ErrorCode.NO_AUTH_ERROR, "无权查看该路线");
        }
        List<PathNode> nodes = learningPathService.listNodesByPathId(pathId);
        return ResultUtils.success(nodes);
    }

    /**
     * 更新路线节点状态 (如: 完成/学习中；置 2 校验前置阶段顺序)
     */
    @PostMapping("/node/status")
    public BaseResponse<Boolean> updateNodeStatus(@RequestParam("nodeId") long nodeId,
                                                  @RequestParam("status") int status,
                                                  HttpServletRequest request) {
        Long userId = userService.getLoginUser(request).getId();
        boolean result = learningPathService.updateNodeStatus(nodeId, status, userId);
        return ResultUtils.success(result, "状态更新成功");
    }
}
