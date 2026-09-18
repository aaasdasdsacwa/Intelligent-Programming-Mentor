package com.tutor.smart.service;

import com.tutor.smart.model.vo.CategoryNodeVO;
import com.tutor.smart.model.vo.PointDetailVO;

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
}
