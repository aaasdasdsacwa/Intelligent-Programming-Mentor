package com.tutor.smart.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.tutor.smart.common.BaseResponse;
import com.tutor.smart.common.ResultUtils;
import com.tutor.smart.model.vo.BankQuestionVO;
import com.tutor.smart.service.QuestionBankService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 客观题库控制层接口（题库中心：选择/判断/简答）
 */
@RestController
@RequestMapping("/question-bank")
public class QuestionBankController {

    @Autowired
    private QuestionBankService questionBankService;

    /**
     * 分页查询题库（语言/主题/题型/难度筛选）
     */
    @GetMapping("/page")
    public BaseResponse<Page<BankQuestionVO>> page(
            @RequestParam(value = "language", required = false) String language,
            @RequestParam(value = "theme", required = false) String theme,
            @RequestParam(value = "type", required = false) String type,
            @RequestParam(value = "difficulty", required = false) String difficulty,
            @RequestParam(value = "current", defaultValue = "1") long current,
            @RequestParam(value = "pageSize", defaultValue = "10") long pageSize) {
        return ResultUtils.success(questionBankService.page(language, theme, type, difficulty, current, pageSize));
    }
}
