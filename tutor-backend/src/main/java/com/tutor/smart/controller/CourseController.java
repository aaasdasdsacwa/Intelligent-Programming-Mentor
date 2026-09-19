package com.tutor.smart.controller;

import com.tutor.smart.common.BaseResponse;
import com.tutor.smart.common.ResultUtils;
import com.tutor.smart.model.vo.CourseDetailVO;
import com.tutor.smart.model.vo.CourseVO;
import com.tutor.smart.service.CourseService;
import com.tutor.smart.service.UserService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 课程中心控制层接口
 */
@RestController
@RequestMapping("/courses")
public class CourseController {

    @Autowired
    private CourseService courseService;

    @Autowired
    private UserService userService;

    /**
     * 已发布课程列表
     */
    @GetMapping
    public BaseResponse<List<CourseVO>> list() {
        return ResultUtils.success(courseService.listCourses());
    }

    /**
     * 课程详情（章节 Markdown 原文内嵌；打开课程记 learn 行为）
     */
    @GetMapping("/{id}")
    public BaseResponse<CourseDetailVO> detail(@PathVariable Long id, HttpServletRequest request) {
        Long userId = userService.getLoginUser(request).getId();
        return ResultUtils.success(courseService.getCourseDetail(id, userId));
    }
}
