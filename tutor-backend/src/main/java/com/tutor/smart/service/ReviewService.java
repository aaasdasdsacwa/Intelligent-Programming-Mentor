package com.tutor.smart.service;

import com.tutor.smart.model.dto.ReviewRequest;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * AI 代码审查与诊断服务接口（做题台入口）
 */
public interface ReviewService {

    /**
     * 发起代码 Review (流式返回)
     *
     * <p>阶段6 起复用 {@link AnalysisService} 的分析内核：同一套带学情与历史错误的 Prompt，
     * 报告同样归档到 ai_analysis_record，做题台与代码分析页看到的结论保持一致。
     *
     * @param userId 当前登录用户（报告归档与历史表现查询都依赖它）
     * @return 用于长连接实时推送的 SseEmitter
     */
    SseEmitter codeReviewStream(ReviewRequest reviewRequest, Long userId);
}
