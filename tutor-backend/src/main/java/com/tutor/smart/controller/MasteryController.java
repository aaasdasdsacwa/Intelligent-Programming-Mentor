package com.tutor.smart.controller;

import com.tutor.smart.common.BaseResponse;
import com.tutor.smart.common.ResultUtils;
import com.tutor.smart.model.vo.MasteryOverviewVO;
import com.tutor.smart.service.MasteryService;
import com.tutor.smart.service.UserService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 知识点掌握度控制层接口
 */
@RestController
@RequestMapping("/mastery")
public class MasteryController {

    @Autowired
    private MasteryService masteryService;

    @Autowired
    private UserService userService;

    /**
     * 用户掌握度总览（无数据时懒迁移：由最近一次已完成测评推导）
     */
    @GetMapping("/overview")
    public BaseResponse<MasteryOverviewVO> getOverview(HttpServletRequest request) {
        Long userId = userService.getLoginUser(request).getId();
        return ResultUtils.success(masteryService.getOverview(userId));
    }
}
