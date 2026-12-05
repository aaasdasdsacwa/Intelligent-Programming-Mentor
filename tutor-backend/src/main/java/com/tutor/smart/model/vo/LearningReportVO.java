package com.tutor.smart.model.vo;

import lombok.Data;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * 学习报告 VO（阶段7 可视化数据源，一次请求把报告页所有图表喂满）
 */
@Data
public class LearningReportVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 统计卡片 */
    private StatsVO stats = new StatsVO();

    /** 能力雷达：按主题聚合的掌握度均值，最多 8 维 */
    private List<RadarItemVO> radar = new ArrayList<>();

    /** 学习热力图：最近一年逐日行为次数，只返回有记录的日期 */
    private List<HeatmapItemVO> heatmap = new ArrayList<>();

    /** 近 30 日提交趋势 */
    private List<TrendItemVO> trend = new ArrayList<>();

    /** 学习行为类型分布 */
    private List<CountItemVO> behaviorDistribution = new ArrayList<>();

    /** 编程题按难度的提交/通过分布 */
    private List<DifficultyStatVO> difficultyStats = new ArrayList<>();

    /** 优势知识点 Top5（掌握度降序） */
    private List<PointScoreVO> strongPoints = new ArrayList<>();

    /** 薄弱知识点 Top5（掌握度升序） */
    private List<PointScoreVO> weakPoints = new ArrayList<>();

    @Data
    public static class StatsVO implements Serializable {
        /** 有学习行为的天数 */
        private Integer studyDays = 0;
        /** 累计学习时长（分钟），learning_record.duration 与 study_session.duration 取较大者 */
        private Integer totalDurationMin = 0;
        /** 当前连续学习天数（含今天则从今天起算，否则从昨天起算） */
        private Integer currentStreak = 0;
        /** 历史最长连续学习天数 */
        private Integer maxStreak = 0;

        private Integer submitCount = 0;
        private Integer acceptedCount = 0;
        /** 通过率百分比，0-100 */
        private Integer acceptRate = 0;
        /** 解出的不同题目数 */
        private Integer solvedProblemCount = 0;

        /** 已产生掌握度数据的知识点数 */
        private Integer testedPointCount = 0;
        /** 掌握度 >= 70 的知识点数 */
        private Integer masteredPointCount = 0;
        /** 平均掌握度 */
        private Integer avgMastery = 0;

        /** 错题本中仍未掌握的题数 */
        private Integer wrongUnmasteredCount = 0;

        /** 进行中的路线名称与进度，无 active 路线时为空 */
        private String activePathName;
        private Integer activePathProgress;
    }

    @Data
    public static class RadarItemVO implements Serializable {
        private String name;
        private Integer value;
        /** 该维度包含的知识点数，用于 tooltip 说明样本量 */
        private Integer pointCount;
    }

    @Data
    public static class HeatmapItemVO implements Serializable {
        /** yyyy-MM-dd */
        private String date;
        private Integer count;
    }

    @Data
    public static class TrendItemVO implements Serializable {
        /** MM-dd */
        private String date;
        private Integer submitCount = 0;
        private Integer acceptedCount = 0;
    }

    @Data
    public static class CountItemVO implements Serializable {
        private String name;
        private Integer value;
    }

    @Data
    public static class DifficultyStatVO implements Serializable {
        private String difficulty;
        private Integer submitCount = 0;
        private Integer acceptedCount = 0;
    }

    @Data
    public static class PointScoreVO implements Serializable {
        private Long pointId;
        private String name;
        private Integer masteryLevel;
    }
}
