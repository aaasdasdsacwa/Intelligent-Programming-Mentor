package com.tutor.smart.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.tutor.smart.mapper.AssessmentQuestionMapper;
import com.tutor.smart.model.entity.AssessmentQuestion;
import com.tutor.smart.model.vo.BankQuestionVO;
import com.tutor.smart.service.QuestionBankService;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;

/**
 * 客观题库服务实现类
 */
@Service
@Slf4j
public class QuestionBankServiceImpl extends ServiceImpl<AssessmentQuestionMapper, AssessmentQuestion> implements QuestionBankService {

    @Override
    public Page<BankQuestionVO> page(String language, String theme, String type, String difficulty,
                                     long current, long pageSize) {
        QueryWrapper<AssessmentQuestion> wrapper = new QueryWrapper<>();
        wrapper.eq(StringUtils.isNotBlank(language), "language", language)
                // 前端按主题展示名筛选（如「Java基础」，与 theme_name 列一致）
                .eq(StringUtils.isNotBlank(theme), "theme_name", theme)
                .eq(StringUtils.isNotBlank(type), "type", type)
                .eq(StringUtils.isNotBlank(difficulty), "difficulty", difficulty)
                .orderByAsc("id");

        Page<AssessmentQuestion> page = this.baseMapper.selectPage(new Page<>(current, pageSize), wrapper);
        Page<BankQuestionVO> voPage = new Page<>(current, pageSize, page.getTotal());
        voPage.setRecords(page.getRecords().stream().map(this::toVO).toList());
        return voPage;
    }

    private BankQuestionVO toVO(AssessmentQuestion q) {
        BankQuestionVO vo = new BankQuestionVO();
        vo.setId(q.getId());
        vo.setLanguage(q.getLanguage());
        vo.setTheme(q.getTheme());
        vo.setThemeName(q.getThemeName());
        vo.setType(q.getType());
        vo.setDifficulty(q.getDifficulty());
        vo.setStem(q.getStem());
        vo.setOptionA(q.getOptionA());
        vo.setOptionB(q.getOptionB());
        vo.setOptionC(q.getOptionC());
        vo.setOptionD(q.getOptionD());
        vo.setCorrectAnswer(q.getCorrectAnswer());
        vo.setAnalysis(q.getAnalysis());
        vo.setKnowledgeTag(q.getKnowledgeTag());
        return vo;
    }
}
