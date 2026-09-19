package com.tutor.smart.controller;

import com.tutor.smart.common.BaseResponse;
import com.tutor.smart.common.BusinessException;
import com.tutor.smart.common.ErrorCode;
import com.tutor.smart.common.ResultUtils;
import com.tutor.smart.model.dto.SessionStartRequest;
import com.tutor.smart.service.StudySessionService;
import com.tutor.smart.service.UserService;
import jakarta.servlet.http.HttpServletRequest;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 学习会话控制层接口（模块停留时长埋点）
 */
@RestController
@RequestMapping("/session")
public class SessionController {

    @Autowired
    private StudySessionService studySessionService;

    @Autowired
    private UserService userService;

    /**
     * 开始新会话（自动结算上一未结束会话）
     */
    @PostMapping("/start")
    public BaseResponse<Long> start(@RequestBody SessionStartRequest sessionStartRequest, HttpServletRequest request) {
        Long userId = userService.getLoginUser(request).getId();
        if (sessionStartRequest == null || StringUtils.isBlank(sessionStartRequest.getSessionType())) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "sessionType 不能为空");
        }
        return ResultUtils.success(studySessionService.start(userId, sessionStartRequest.getSessionType()));
    }

    /**
     * 结束当前会话（幂等）
     */
    @PostMapping("/end")
    public BaseResponse<Boolean> end(HttpServletRequest request) {
        Long userId = userService.getLoginUser(request).getId();
        studySessionService.end(userId);
        return ResultUtils.success(true);
    }
}
