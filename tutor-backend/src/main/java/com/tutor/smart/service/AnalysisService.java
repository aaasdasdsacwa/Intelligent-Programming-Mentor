package com.tutor.smart.service;

import com.tutor.smart.model.dto.AnalysisRequest;
import com.tutor.smart.model.vo.AnalysisRecordVO;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;

/**
 * AI 代码分析服务（阶段6）
 *
 * <p>与阶段 1 的单纯 Code Review 相比，这里把三份上下文一起喂给模型：
 * 当前代码、这次的判题结果、以及该生在这道题/这些知识点上的历史错误与掌握度，
 * 生成的报告落 ai_analysis_record 存档。
 */
public interface AnalysisService {

    /**
     * 流式生成分析报告，生成完毕后整篇落库
     */
    SseEmitter analyzeStream(Long userId, AnalysisRequest analysisRequest);

    /**
     * 我的分析历史（不含报告全文）
     */
    List<AnalysisRecordVO> listRecords(Long userId, Integer limit);

    /**
     * 单条分析详情（含报告全文）
     */
    AnalysisRecordVO getRecord(Long userId, Long id);

    /**
     * 删除一条分析记录
     */
    void deleteRecord(Long userId, Long id);
}
