package com.tutor.smart.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.tutor.smart.common.BusinessException;
import com.tutor.smart.common.ErrorCode;
import com.tutor.smart.mapper.CourseChapterMapper;
import com.tutor.smart.mapper.CourseMapper;
import com.tutor.smart.mapper.LearningResourceMapper;
import com.tutor.smart.model.entity.Course;
import com.tutor.smart.model.entity.CourseChapter;
import com.tutor.smart.model.entity.LearningResource;
import com.tutor.smart.model.vo.CourseDetailVO;
import com.tutor.smart.model.vo.CourseVO;
import com.tutor.smart.service.CourseService;
import com.tutor.smart.service.LearningRecordService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 课程中心服务实现类
 */
@Service
@Slf4j
public class CourseServiceImpl extends ServiceImpl<CourseMapper, Course> implements CourseService {

    @Autowired
    private CourseChapterMapper chapterMapper;

    @Autowired
    private LearningResourceMapper resourceMapper;

    @Autowired
    private LearningRecordService learningRecordService;

    @Override
    public List<CourseVO> listCourses() {
        List<Course> courses = this.baseMapper.selectList(
                new QueryWrapper<Course>().eq("status", 1).orderByAsc("id"));
        if (courses.isEmpty()) {
            return List.of();
        }
        // 一次查询全部章节，统计各课程章节数与去重资源数
        List<Long> courseIds = courses.stream().map(Course::getId).toList();
        List<CourseChapter> chapters = chapterMapper.selectList(
                new QueryWrapper<CourseChapter>().in("course_id", courseIds).orderByAsc("sequence"));
        Map<Long, List<CourseChapter>> chaptersByCourse = chapters.stream()
                .collect(Collectors.groupingBy(CourseChapter::getCourseId));

        List<CourseVO> result = new ArrayList<>();
        for (Course course : courses) {
            CourseVO vo = new CourseVO();
            vo.setId(course.getId());
            vo.setTitle(course.getTitle());
            vo.setCover(course.getCover());
            vo.setDescription(course.getDescription());
            vo.setDifficulty(course.getDifficulty());
            List<CourseChapter> list = chaptersByCourse.getOrDefault(course.getId(), List.of());
            vo.setChapterCount(list.size());
            Set<Long> resourceIds = list.stream().map(CourseChapter::getResourceId)
                    .filter(id -> id != null).collect(Collectors.toSet());
            vo.setResourceCount(resourceIds.size());
            result.add(vo);
        }
        return result;
    }

    @Override
    public CourseDetailVO getCourseDetail(Long courseId, Long userId) {
        Course course = this.baseMapper.selectById(courseId);
        if (course == null || course.getStatus() == null || course.getStatus() != 1) {
            throw new BusinessException(ErrorCode.NOT_FOUND_ERROR, "课程不存在");
        }

        // 学习行为采集：打开课程记 learn
        if (userId != null) {
            learningRecordService.record(userId, "learn", null, null, null,
                    null, "学习课程：" + course.getTitle());
        }

        CourseDetailVO vo = new CourseDetailVO();
        vo.setId(course.getId());
        vo.setTitle(course.getTitle());
        vo.setCover(course.getCover());
        vo.setDescription(course.getDescription());
        vo.setDifficulty(course.getDifficulty());

        List<CourseChapter> chapters = chapterMapper.selectList(
                new QueryWrapper<CourseChapter>().eq("course_id", courseId).orderByAsc("sequence"));
        for (CourseChapter ch : chapters) {
            CourseDetailVO.ChapterVO cv = new CourseDetailVO.ChapterVO();
            cv.setId(ch.getId());
            cv.setTitle(ch.getTitle());
            cv.setSequence(ch.getSequence());
            cv.setContent(ch.getContent());
            vo.getChapters().add(cv);
        }

        // 章节关联的去重学习资源
        List<Long> resourceIds = chapters.stream().map(CourseChapter::getResourceId)
                .filter(id -> id != null).distinct().toList();
        if (!resourceIds.isEmpty()) {
            Map<Long, LearningResource> resourceMap = resourceMapper.selectBatchIds(resourceIds).stream()
                    .collect(Collectors.toMap(LearningResource::getId, Function.identity(), (a, b) -> a));
            for (Long rid : resourceIds) {
                LearningResource res = resourceMap.get(rid);
                if (res == null) {
                    continue;
                }
                CourseDetailVO.ResourceVO rv = new CourseDetailVO.ResourceVO();
                rv.setId(res.getId());
                rv.setType(res.getType());
                rv.setTitle(res.getTitle());
                rv.setUrl(res.getUrl());
                rv.setDescription(res.getDescription());
                vo.getResources().add(rv);
            }
        }
        return vo;
    }
}
