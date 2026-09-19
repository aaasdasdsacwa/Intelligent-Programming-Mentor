package com.tutor.smart.service;

import com.tutor.smart.model.entity.KnowledgePoint;
import com.tutor.smart.model.vo.CategoryNodeVO;
import com.tutor.smart.model.vo.PointDetailVO;
import com.tutor.smart.model.vo.ProblemVO;

import java.util.List;

/**
 * 知识点体系服务
 */
public interface KnowledgeService {

    /**
     * 知识树（5 语言 → 24 主题 → 知识点，不含虚拟根）
     */
    List<CategoryNodeVO> getTree();

    /**
     * 知识点详情（含依赖关系/学习资源/关联课程章节/当前用户掌握度）
     */
    PointDetailVO getPointDetail(Long pointId, Long userId);

    /**
     * 按语言查询知识点清单（Prompt 注入受控词表与路线节点绑定候选集）
     * 语言值兼容前端表单（Java/Python/Go/CPlusPlus/JavaScript）
     */
    List<KnowledgePoint> listPointsByLanguage(String language);

    /**
     * 知识点关联编程题（阶段5：problem_knowledge 多对多，详情页挂题）
     */
    List<ProblemVO> listProblemsByPoint(Long pointId);
}
