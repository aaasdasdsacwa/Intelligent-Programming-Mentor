package com.tutor.smart.model.vo;

import lombok.Data;
import java.util.ArrayList;
import java.util.List;

/**
 * 课程详情 VO（章节 Markdown 原文内嵌）
 */
@Data
public class CourseDetailVO {

    private Long id;

    private String title;

    private String cover;

    private String description;

    private String difficulty;

    private List<ChapterVO> chapters = new ArrayList<>();

    /** 课程章节关联的去重学习资源 */
    private List<ResourceVO> resources = new ArrayList<>();

    @Data
    public static class ChapterVO {
        private Long id;
        private String title;
        private Integer sequence;
        /** Markdown 原文（前端 marked 渲染） */
        private String content;
    }

    @Data
    public static class ResourceVO {
        private Long id;
        private String type;
        private String title;
        private String url;
        private String description;
    }
}
