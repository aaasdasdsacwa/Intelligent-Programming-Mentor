package com.tutor.smart.model.vo;

import lombok.Data;

/**
 * 课程列表项 VO
 */
@Data
public class CourseVO {

    private Long id;

    private String title;

    private String cover;

    private String description;

    private String difficulty;

    private Integer chapterCount;

    /** 章节关联的去重资源数 */
    private Integer resourceCount;
}
