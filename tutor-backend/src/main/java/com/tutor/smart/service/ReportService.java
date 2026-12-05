package com.tutor.smart.service;

import com.tutor.smart.model.vo.LearningReportVO;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * 学习报告服务（阶段7）
 */
public interface ReportService {

    /** 学习报告全量数据（统计卡、雷达、热力图、趋势、优势/薄弱点） */
    LearningReportVO getReport(Long userId);

    /**
     * 基于报告数据流式生成 AI 学习总结与建议，生成完毕后存档到 ai_analysis_record（target_type=report）
     */
    SseEmitter aiSummaryStream(Long userId);
}
