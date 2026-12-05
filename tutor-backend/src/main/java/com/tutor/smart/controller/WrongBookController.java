package com.tutor.smart.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.tutor.smart.common.BaseResponse;
import com.tutor.smart.common.BusinessException;
import com.tutor.smart.common.ErrorCode;
import com.tutor.smart.common.ResultUtils;
import com.tutor.smart.model.dto.WrongRetryRequest;
import com.tutor.smart.model.vo.WrongQuestionVO;
import com.tutor.smart.model.vo.WrongRetryQuestionVO;
import com.tutor.smart.model.vo.WrongRetryVO;
import com.tutor.smart.service.UserService;
import com.tutor.smart.service.WrongBookService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.Data;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 错题本控制器（阶段5：编程题 WA 与客观题答错统一沉淀）
 */
@RestController
@RequestMapping("/wrong")
public class WrongBookController {

    @Autowired
    private WrongBookService wrongBookService;

    @Autowired
    private UserService userService;

    /**
     * 错题分页（questionType: code/objective 可空；status: 0 未掌握/1 已掌握/2 已加强 可空）
     */
    @GetMapping("/page")
    public BaseResponse<Page<WrongQuestionVO>> page(
            @RequestParam(value = "questionType", required = false) String questionType,
            @RequestParam(value = "status", required = false) Integer status,
            @RequestParam(value = "current", defaultValue = "1") long current,
            @RequestParam(value = "pageSize", defaultValue = "10") long pageSize,
            HttpServletRequest request) {
        Long userId = userService.getLoginUser(request).getId();
        return ResultUtils.success(wrongBookService.page(userId, questionType, status, current, pageSize));
    }

    /**
     * 再练取题（仅客观题）：完整题干与选项，不含答案
     */
    @GetMapping("/retry-question")
    public BaseResponse<WrongRetryQuestionVO> getRetryQuestion(@RequestParam("id") Long id, HttpServletRequest request) {
        if (id == null || id <= 0) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR);
        }
        Long userId = userService.getLoginUser(request).getId();
        return ResultUtils.success(wrongBookService.getRetryQuestion(userId, id));
    }

    /**
     * 单题再练（仅客观题）：权威判分 + 错题状态更新 + 掌握度重算
     */
    @PostMapping("/retry")
    public BaseResponse<WrongRetryVO> retry(@RequestBody WrongRetryRequest retryRequest, HttpServletRequest request) {
        if (retryRequest == null || retryRequest.getId() == null) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR);
        }
        Long userId = userService.getLoginUser(request).getId();
        return ResultUtils.success(wrongBookService.retry(userId, retryRequest.getId(), retryRequest.getAnswer()));
    }

    /**
     * 标记已掌握
     */
    @PostMapping("/mark-mastered")
    public BaseResponse<Boolean> markMastered(@RequestBody IdRequest idRequest, HttpServletRequest request) {
        if (idRequest == null || idRequest.getId() == null) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR);
        }
        Long userId = userService.getLoginUser(request).getId();
        wrongBookService.markMastered(userId, idRequest.getId());
        return ResultUtils.success(true, "已标记为掌握");
    }

    /**
     * 移除错题（支持批量）
     */
    @PostMapping("/remove")
    public BaseResponse<Boolean> remove(@RequestBody IdsRequest idsRequest, HttpServletRequest request) {
        if (idsRequest == null || idsRequest.getIds() == null || idsRequest.getIds().isEmpty()) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR);
        }
        Long userId = userService.getLoginUser(request).getId();
        wrongBookService.remove(userId, idsRequest.getIds());
        return ResultUtils.success(true, "已移除错题");
    }

    @Data
    public static class IdRequest {
        private Long id;
    }

    @Data
    public static class IdsRequest {
        private List<Long> ids;
    }
}
