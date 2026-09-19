package com.tutor.smart.model.vo;

import lombok.Data;
import java.util.ArrayList;
import java.util.List;

/**
 * 学习路线 VO（active 路线 + 节点，节点携带关联知识点与掌握度）
 */
@Data
public class PathVO {

    private Long pathId;

    private String name;

    private String language;

    private String target;

    /** active 进行中 / archived 已归档 */
    private String status;

    /** 进度 0-100 */
    private Integer progress;

    private List<PathNodeVO> nodes = new ArrayList<>();

    @Data
    public static class PathNodeVO {
        private Long id;
        private String nodeName;
        private String nodeDesc;
        private String matchedTag;
        private Integer sequence;
        /** 0-未开始 1-学习中 2-已完成 */
        private Integer status;
        /** 关联知识点（老节点或绑定失败为 null） */
        private PointBriefVO point;
    }

    @Data
    public static class PointBriefVO {
        private Long id;
        private String tag;
        private String name;
        private String difficulty;
        /** 当前用户掌握度（未测评该点为 null） */
        private Integer masteryLevel;
        /** L1 入门 / L2 进阶 / L3 熟练（未测评该点为 null） */
        private String level;
    }
}
