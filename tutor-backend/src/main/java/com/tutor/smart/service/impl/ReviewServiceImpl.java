package com.tutor.smart.service.impl;

import com.tutor.smart.model.dto.AnalysisRequest;
import com.tutor.smart.model.dto.ReviewRequest;
import com.tutor.smart.service.AnalysisService;
import com.tutor.smart.service.ReviewService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * AI 代码审查与诊断服务实现类
 *
 * <p>阶段6 改为薄适配层：把做题台的请求翻译成一次现场代码分析，
 * 诊断逻辑、Prompt 与归档全部收敛在 {@link AnalysisService}，避免两处 Prompt 各说各话。
 */
@Service
@Slf4j
public class ReviewServiceImpl implements ReviewService {

    @Autowired
    private AnalysisService analysisService;

    @Override
    public SseEmitter codeReviewStream(ReviewRequest reviewRequest, Long userId) {
        AnalysisRequest analysisRequest = new AnalysisRequest();
        analysisRequest.setProblemId(reviewRequest.getProblemId());
        analysisRequest.setCode(reviewRequest.getCode());
        analysisRequest.setLanguage(reviewRequest.getLanguage());
        analysisRequest.setErrorMsg(reviewRequest.getErrorMsg());
        return analysisService.analyzeStream(userId, analysisRequest);
    }
}
