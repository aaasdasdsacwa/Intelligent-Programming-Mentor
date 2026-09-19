package com.tutor.smart.controller;

import com.tutor.smart.common.BaseResponse;
import com.tutor.smart.common.ResultUtils;
import com.tutor.smart.model.vo.RecommendOverviewVO;
import com.tutor.smart.service.RecommendationService;
import com.tutor.smart.service.UserService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 个性化推荐控制层接口
 */
@RestController
@RequestMapping("/recommend")
public class RecommendController {

    @Autowired
    private RecommendationService recommendationService;

    @Autowired
    private UserService userService;

    /**
     * 推荐总览：薄弱知识点 + 资源/课程章节/编程题 + 推荐课程
     */
    @GetMapping("/overview")
    public BaseResponse<RecommendOverviewVO> getOverview(HttpServletRequest request) {
        Long userId = userService.getLoginUser(request).getId();
        return ResultUtils.success(recommendationService.getOverview(userId));
    }
}
