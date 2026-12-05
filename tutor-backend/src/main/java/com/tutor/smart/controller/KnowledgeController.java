package com.tutor.smart.controller;

import com.tutor.smart.common.BaseResponse;
import com.tutor.smart.common.ResultUtils;
import com.tutor.smart.model.vo.CategoryNodeVO;
import com.tutor.smart.model.vo.PointDetailVO;
import com.tutor.smart.model.vo.ProblemVO;
import com.tutor.smart.service.KnowledgeService;
import com.tutor.smart.service.UserService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 知识点体系控制层接口
 */
@RestController
@RequestMapping("/knowledge")
public class KnowledgeController {

    @Autowired
    private KnowledgeService knowledgeService;

    @Autowired
    private UserService userService;

    /**
     * 知识树（5 语言 → 24 主题 → 知识点）
     */
    @GetMapping("/tree")
    public BaseResponse<List<CategoryNodeVO>> getTree() {
        return ResultUtils.success(knowledgeService.getTree());
    }

    /**
     * 知识点详情（含当前用户掌握度，故需登录态）
     */
    @GetMapping("/point/{id}")
    public BaseResponse<PointDetailVO> getPointDetail(@PathVariable Long id, HttpServletRequest request) {
        Long userId = userService.getLoginUser(request).getId();
        return ResultUtils.success(knowledgeService.getPointDetail(id, userId));
    }

    /**
     * 知识点关联编程题（阶段5：problem_knowledge 多对多）
     */
    @GetMapping("/point/{id}/problems")
    public BaseResponse<List<ProblemVO>> getPointProblems(@PathVariable Long id) {
        return ResultUtils.success(knowledgeService.listProblemsByPoint(id));
    }
}
