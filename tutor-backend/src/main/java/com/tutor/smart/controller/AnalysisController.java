package com.tutor.smart.controller;

import com.tutor.smart.common.BaseResponse;
import com.tutor.smart.common.BusinessException;
import com.tutor.smart.common.ErrorCode;
import com.tutor.smart.common.ResultUtils;
import com.tutor.smart.model.dto.AnalysisRequest;
import com.tutor.smart.model.vo.AnalysisRecordVO;
import com.tutor.smart.service.AnalysisService;
import com.tutor.smart.service.UserService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.Data;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;

/**
 * AI 代码分析控制层（阶段6：代码分析页）
 */
@RestController
@RequestMapping("/analysis")
public class AnalysisController {

    @Autowired
    private AnalysisService analysisService;

    @Autowired
    private UserService userService;

    /**
     * 流式生成分析报告（传 submissionId 分析历史提交，或传 problemId + code 现场诊断）
     */
    @PostMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter analyzeStream(@RequestBody AnalysisRequest analysisRequest, HttpServletRequest request) {
        // 登录态需在当前请求线程内解析，SSE 的推送发生在大模型回调线程上
        Long userId = userService.getLoginUser(request).getId();
        return analysisService.analyzeStream(userId, analysisRequest);
    }

    /**
     * 我的分析历史（不含报告全文）
     */
    @GetMapping("/records")
    public BaseResponse<List<AnalysisRecordVO>> listRecords(
            @RequestParam(value = "limit", required = false) Integer limit, HttpServletRequest request) {
        Long userId = userService.getLoginUser(request).getId();
        return ResultUtils.success(analysisService.listRecords(userId, limit));
    }

    /**
     * 单条分析详情（含报告全文）
     */
    @GetMapping("/record")
    public BaseResponse<AnalysisRecordVO> getRecord(@RequestParam("id") Long id, HttpServletRequest request) {
        Long userId = userService.getLoginUser(request).getId();
        return ResultUtils.success(analysisService.getRecord(userId, id));
    }

    /**
     * 删除一条分析记录
     */
    @PostMapping("/record/delete")
    public BaseResponse<Boolean> deleteRecord(@RequestBody IdRequest idRequest, HttpServletRequest request) {
        if (idRequest == null || idRequest.getId() == null) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR);
        }
        Long userId = userService.getLoginUser(request).getId();
        analysisService.deleteRecord(userId, idRequest.getId());
        return ResultUtils.success(true, "分析记录已删除");
    }

    @Data
    public static class IdRequest {
        private Long id;
    }
}
