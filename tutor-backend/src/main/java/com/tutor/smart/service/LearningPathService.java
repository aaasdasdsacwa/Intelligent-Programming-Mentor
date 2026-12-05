package com.tutor.smart.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.tutor.smart.model.dto.PathGenerateRequest;
import com.tutor.smart.model.entity.LearningPath;
import com.tutor.smart.model.entity.PathNode;
import com.tutor.smart.model.vo.AdjustmentRecordVO;
import com.tutor.smart.model.vo.PathVO;
import jakarta.servlet.http.HttpServletRequest;

import java.util.List;

/**
 * 学习路径服务接口
 */
public interface LearningPathService extends IService<LearningPath> {

    /**
     * AI 生成学习路线图并保存到数据库
     * @return 生成的学习路径主表 ID
     */
    long generateLearningPath(PathGenerateRequest generateRequest, HttpServletRequest request);
    /**
     * 获取节点的简单介绍（内置 AI 懒加载数据库缓存机制）
     */
    String getNodeDetail(Long nodeId, Long userId);
    /**
     * 获取指定路径下的所有节点列表
     */
    List<PathNode> listNodesByPathId(long pathId);

    /**
     * 更新某个路线节点的状态 (手动勾选完成/切换学习中)
     */
    boolean updateNodeStatus(long nodeId, int status, Long userId);

    /**
     * 我的 active 路线（含节点、关联知识点与掌握度），无则返回 null
     */
    PathVO getMyActivePath(Long userId);

    /**
     * 知识树模板生成路线（不依赖 AI，测评完成后自动更新路线用）
     * 旧 active 路线自动归档；节点直接绑定知识点并做掌握度初始化
     *
     * @return 新路线 id
     */
    long generateTemplatePath(Long userId, String language, String target);

    /**
     * 路线的调整记录（按时间倒序，校验归属）
     */
    List<AdjustmentRecordVO> listAdjustments(Long pathId, Long userId);
}