package com.tutor.smart.controller;

import com.tutor.smart.common.BaseResponse;
import com.tutor.smart.common.ResultUtils;
import com.tutor.smart.model.vo.LearningReportVO;
import com.tutor.smart.service.ReportService;
import com.tutor.smart.service.UserService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * 学习报告控制层接口（阶段7）
 */
@RestController
@RequestMapping("/report")
public class ReportController {

    @Autowired
    private ReportService reportService;

    @Autowired
    private UserService userService;

    /**
     * 学习报告全量数据（报告页一次拉齐所有图表）
     */
    @GetMapping("/overview")
    public BaseResponse<LearningReportVO> overview(HttpServletRequest request) {
        Long userId = userService.getLoginUser(request).getId();
        return ResultUtils.success(reportService.getReport(userId));
    }

    /**
     * AI 学习总结（SSE 流式）。用 POST 是为了和其它流式接口保持一致，前端统一走 streamSse
     */
    @PostMapping(value = "/ai-summary/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter aiSummaryStream(HttpServletRequest request) {
        Long userId = userService.getLoginUser(request).getId();
        return reportService.aiSummaryStream(userId);
    }
}
