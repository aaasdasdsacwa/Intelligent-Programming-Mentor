package com.tutor.smart.service;

import com.tutor.smart.model.vo.CourseDetailVO;
import com.tutor.smart.model.vo.CourseVO;

import java.util.List;

/**
 * 课程中心服务
 */
public interface CourseService {

    /**
     * 已发布课程列表
     */
    List<CourseVO> listCourses();

    /**
     * 课程详情（章节 Markdown 原文内嵌；打开课程记 learn 行为）
     */
    CourseDetailVO getCourseDetail(Long courseId, Long userId);
}
