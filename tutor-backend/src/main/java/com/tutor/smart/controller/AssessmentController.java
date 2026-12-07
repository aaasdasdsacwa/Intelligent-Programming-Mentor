package com.tutor.smart.controller;

import com.tutor.smart.common.BaseResponse;
import com.tutor.smart.common.BusinessException;
import com.tutor.smart.common.ErrorCode;
import com.tutor.smart.common.ResultUtils;
import com.tutor.smart.model.dto.AssessmentSubmitRequest;
import com.tutor.smart.model.vo.AssessmentQuestionVO;
import com.tutor.smart.model.vo.AssessmentResultVO;
import com.tutor.smart.model.vo.AssessmentStartVO;
import com.tutor.smart.model.vo.AssessmentStatusVO;
import com.tutor.smart.model.vo.AssessmentSubmitVO;
import com.tutor.smart.service.AssessmentService;
import com.tutor.smart.service.UserService;
import jakarta.servlet.http.HttpServletRequest;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 能力测评控制层接口
 */
@RestController
@RequestMapping("/assessment")
public class AssessmentController {

    @Autowired
    private AssessmentService assessmentService;

    @Autowired
    private UserService userService;

    /**
     * 开始测评（有进行中记录则恢复返回）
     */
    @PostMapping("/start")
    public BaseResponse<AssessmentStartVO> start(@RequestParam(value = "language", required = false) String language,
                                                HttpServletRequest request) {
        AssessmentStartVO startVO = assessmentService.start(language, request);
        return ResultUtils.success(startVO);
    }

    /**
     * 获取下一题
     */
    @GetMapping("/next")
    public BaseResponse<AssessmentQuestionVO> next(@RequestParam("recordId") Long recordId, HttpServletRequest request) {
        if (recordId == null) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR);
        }
        Long userId = userService.getLoginUser(request).getId();
        AssessmentQuestionVO questionVO = assessmentService.getNext(recordId, userId);
        return ResultUtils.success(questionVO);
    }

    /**
     * 提交答案（返回对错反馈；最后一题完成收尾生成能力画像）
     */
    @PostMapping("/submit")
    public BaseResponse<AssessmentSubmitVO> submit(@RequestBody AssessmentSubmitRequest submitRequest, HttpServletRequest request) {
        if (submitRequest == null) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR);
        }
        Long userId = userService.getLoginUser(request).getId();
        AssessmentSubmitVO submitVO = assessmentService.submit(submitRequest, userId);
        return ResultUtils.success(submitVO);
    }

    /**
     * 查询测评结果（recordId 传 "latest" 取最近一次已完成记录）
     */
    @GetMapping("/result")
    public BaseResponse<AssessmentResultVO> result(@RequestParam(value = "recordId", required = false) String recordId,
                                                   @RequestParam(value = "language", required = false) String language,
                                                   HttpServletRequest request) {
        Long userId = userService.getLoginUser(request).getId();
        Long rid = null;
        if (StringUtils.isNotBlank(recordId) && !"latest".equals(recordId)) {
            try {
                rid = Long.valueOf(recordId);
            } catch (NumberFormatException e) {
                throw new BusinessException(ErrorCode.PARAMS_ERROR, "recordId 不合法");
            }
        }
        AssessmentResultVO resultVO = assessmentService.getResult(rid, language, userId);
        return ResultUtils.success(resultVO);
    }

    /**
     * 测评状态聚合（首页引导横幅判定）
     */
    @GetMapping("/status")
    public BaseResponse<AssessmentStatusVO> status(HttpServletRequest request) {
        Long userId = userService.getLoginUser(request).getId();
        AssessmentStatusVO statusVO = assessmentService.getStatus(userId);
        return ResultUtils.success(statusVO);
    }
}
