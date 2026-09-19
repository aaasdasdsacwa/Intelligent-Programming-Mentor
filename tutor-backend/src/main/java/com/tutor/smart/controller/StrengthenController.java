package com.tutor.smart.controller;

import com.tutor.smart.common.BaseResponse;
import com.tutor.smart.common.BusinessException;
import com.tutor.smart.common.ErrorCode;
import com.tutor.smart.common.ResultUtils;
import com.tutor.smart.model.dto.StrengthenGenerateRequest;
import com.tutor.smart.model.dto.StrengthenSubmitRequest;
import com.tutor.smart.model.vo.StrengthenPlanVO;
import com.tutor.smart.model.vo.StrengthenQuestionVO;
import com.tutor.smart.model.vo.StrengthenResultVO;
import com.tutor.smart.service.StrengthenService;
import com.tutor.smart.service.UserService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 强化训练控制器（阶段5：薄弱点/错题驱动出题、权威判分、掌握度重算）
 */
@RestController
@RequestMapping("/strengthen")
public class StrengthenController {

    @Autowired
    private StrengthenService strengthenService;

    @Autowired
    private UserService userService;

    /**
     * 训练计划：薄弱点 + 错题统计
     */
    @GetMapping("/plan")
    public BaseResponse<StrengthenPlanVO> plan(HttpServletRequest request) {
        Long userId = userService.getLoginUser(request).getId();
        return ResultUtils.success(strengthenService.getPlan(userId));
    }

    /**
     * 生成训练题组（含答案，自学即时反馈；收尾统一权威判分）
     */
    @PostMapping("/generate")
    public BaseResponse<List<StrengthenQuestionVO>> generate(@RequestBody StrengthenGenerateRequest generateRequest,
                                                             HttpServletRequest request) {
        if (generateRequest == null) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR);
        }
        Long userId = userService.getLoginUser(request).getId();
        return ResultUtils.success(strengthenService.generate(userId, generateRequest.getCount(), generateRequest.getPointIds()));
    }

    /**
     * 整组提交（服务端权威判分 + 行为记录 + 错题本 + 掌握度重算 + 路线联动）
     */
    @PostMapping("/submit")
    public BaseResponse<StrengthenResultVO> submit(@RequestBody StrengthenSubmitRequest submitRequest,
                                                   HttpServletRequest request) {
        if (submitRequest == null || submitRequest.getQuestions() == null || submitRequest.getQuestions().isEmpty()) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR);
        }
        Long userId = userService.getLoginUser(request).getId();
        List<Long> questionIds = submitRequest.getQuestions().stream()
                .map(StrengthenSubmitRequest.Item::getQuestionId).toList();
        List<String> answers = submitRequest.getQuestions().stream()
                .map(StrengthenSubmitRequest.Item::getAnswer).toList();
        return ResultUtils.success(strengthenService.submit(userId, questionIds, answers));
    }
}
