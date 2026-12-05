package com.tutor.smart.model.vo;

import lombok.Data;
import java.util.ArrayList;
import java.util.List;

/**
 * 知识树节点 VO（语言/主题两级；知识点挂在主题节点的 points 上）
 */
@Data
public class CategoryNodeVO {

    private Long id;

    private String name;

    private Long parentId;

    private String icon;

    private String description;

    private Integer sort;

    /** 子分类（仅语言节点使用） */
    private List<CategoryNodeVO> children = new ArrayList<>();

    /** 知识点列表（仅主题节点使用） */
    private List<PointBriefVO> points = new ArrayList<>();

    @Data
    public static class PointBriefVO {
        private Long id;
        private String tag;
        private String name;
        private String difficulty;
        private Integer sort;
    }
}
