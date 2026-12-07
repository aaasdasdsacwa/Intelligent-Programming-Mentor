package com.tutor.smart.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.tutor.smart.model.dto.AssessmentSubmitRequest;
import com.tutor.smart.model.entity.AssessmentRecord;
import com.tutor.smart.model.vo.AssessmentQuestionVO;
import com.tutor.smart.model.vo.AssessmentResultVO;
import com.tutor.smart.model.vo.AssessmentStartVO;
import com.tutor.smart.model.vo.AssessmentStatusVO;
import com.tutor.smart.model.vo.AssessmentSubmitVO;
import jakarta.servlet.http.HttpServletRequest;

/**
 * 能力测评服务（自适应出题 + 判分 + 能力画像生成）
 */
public interface AssessmentService extends IService<AssessmentRecord> {

    /**
     * 开始测评（有进行中记录则恢复返回）
     */
    AssessmentStartVO start(String language, HttpServletRequest request);

    /**
     * 获取下一题（纯函数推导，幂等）
     */
    AssessmentQuestionVO getNext(Long recordId, Long userId);

    /**
     * 提交答案（幂等防重放 + 进度校验 + 乐观锁）
     */
    AssessmentSubmitVO submit(AssessmentSubmitRequest submitRequest, Long userId);

    /**
     * 查询测评结果（recordId 传 "latest" 取最近一次已完成记录）
     */
    AssessmentResultVO getResult(Long recordId, String language, Long userId);

    /**
     * 查询测评状态聚合（首页引导横幅判定）
     */
    AssessmentStatusVO getStatus(Long userId);
}
