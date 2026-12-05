package com.tutor.smart.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.tutor.smart.model.vo.BankQuestionVO;

/**
 * 客观题库服务（题库中心：选择/判断/简答浏览）
 */
public interface QuestionBankService {

    /**
     * 分页查询题库（按语言/主题/题型/难度筛选，含答案与解析）
     */
    Page<BankQuestionVO> page(String language, String theme, String type, String difficulty,
                              long current, long pageSize);
}
