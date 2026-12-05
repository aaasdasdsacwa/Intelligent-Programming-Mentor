package com.tutor.smart.controller;

import com.tutor.smart.common.BaseResponse;
import com.tutor.smart.common.ResultUtils;
import com.tutor.smart.model.dto.QaRequest;
import com.tutor.smart.model.vo.QaAnswerVO;
import com.tutor.smart.service.QaService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;
import jakarta.servlet.http.HttpServletRequest;

/**
 * AI 智能问答与概念科普 API
 */
@RestController
@RequestMapping("/qa") // 💡 此处去掉了多余的 /api，自动应用全局的 context-path [/api]
public class QaController {

    private final QaService qaService;

    @Autowired
    public QaController(QaService qaService) {
        this.qaService = qaService;
    }

    /**
     * 单轮提问（阶段6：返回体带回 sessionId，前端下次提问回传即可续接上下文）
     */
    @PostMapping("/chat")
    public BaseResponse<QaAnswerVO> chat(@RequestBody QaRequest qaRequest, HttpServletRequest request) {
        return ResultUtils.success(qaService.getAnswer(qaRequest, request));
    }
}
