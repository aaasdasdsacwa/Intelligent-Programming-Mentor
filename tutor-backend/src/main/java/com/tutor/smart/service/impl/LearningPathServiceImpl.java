package com.tutor.smart.service.impl;

import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.tutor.smart.common.BusinessException;
import com.tutor.smart.common.ErrorCode;
import com.tutor.smart.mapper.KnowledgePointMapper;
import com.tutor.smart.mapper.KnowledgeRelationMapper;
import com.tutor.smart.mapper.LearningPathMapper;
import com.tutor.smart.mapper.PathNodeMapper;
import com.tutor.smart.mapper.UserKnowledgeMasteryMapper;
import com.tutor.smart.model.dto.PathGenerateRequest;
import com.tutor.smart.model.entity.KnowledgePoint;
import com.tutor.smart.model.entity.KnowledgeRelation;
import com.tutor.smart.model.entity.LearningPath;
import com.tutor.smart.model.entity.PathNode;
import com.tutor.smart.model.entity.UserKnowledgeMastery;
import com.tutor.smart.model.vo.AdjustmentRecordVO;
import com.tutor.smart.model.vo.PathVO;
import com.tutor.smart.model.vo.UserVO;
import com.tutor.smart.service.KnowledgeService;
import com.tutor.smart.service.LearningPathService;
import com.tutor.smart.service.LearningRecordService;
import com.tutor.smart.service.PathAdjustService;
import com.tutor.smart.service.UserService;
import dev.langchain4j.model.chat.ChatLanguageModel;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import jakarta.servlet.http.HttpServletRequest;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import java.util.stream.Collectors;
/**
 * 学习路径服务实现类
 */
@Service
@Slf4j
public class LearningPathServiceImpl extends ServiceImpl<LearningPathMapper, LearningPath> implements LearningPathService {

    @Autowired
    private UserService userService;

    @Autowired
    private PathNodeMapper pathNodeMapper;

    @Autowired
    private ChatLanguageModel chatModel;

    @Autowired
    private KnowledgeService knowledgeService;

    @Autowired
    private PathAdjustService pathAdjustService;

    @Autowired
    private LearningRecordService learningRecordService;

    @Autowired
    private KnowledgePointMapper knowledgePointMapper;

    @Autowired
    private KnowledgeRelationMapper knowledgeRelationMapper;

    @Autowired
    private UserKnowledgeMasteryMapper masteryMapper;

    @Override
    public String getNodeDetail(Long nodeId, Long userId) {
        if (nodeId == null || nodeId <= 0) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR);
        }
        // 1. 查询数据库中该节点的数据
        PathNode node = pathNodeMapper.selectById(nodeId);
        if (node == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND_ERROR, "路线节点不存在");
        }
        requireOwnedPath(node, userId);

        // 2. 🌟 懒加载核心：如果数据库里该字段不为空，说明已经生成并保存过，直接秒级返回缓存，不再扣除大模型额度
        if (StringUtils.isNotBlank(node.getDetail())) {
            log.info("🎯 命中数据库缓存，直接返回节点【{}】的简单介绍", node.getNodeName());
            recordLearn(node);
            return node.getDetail();
        }

        // 3. 如果数据库里没有，则组装指令调用大模型生成
        log.info("🔮 数据库未命中缓存，正在调用 AI 生成节点【{}】的简单介绍...", node.getNodeName());
        String prompt = "你是一位专业的计算机科学导师。请为学生深度科普并讲解技术概念/知识点：【" + node.getNodeName() + "】。\n\n"
                + "要求内容结构条理清晰，包含以下四个维度：\n"
                + "1. 核心定义与基本原理：用通俗易懂的语言解释它是什么、它是如何工作的。\n"
                + "2. 关键应用场景：在真实的工业界开发中，什么情况下我们会使用它。\n"
                + "3. 极简代码示例：给出一个极简、典型的核心代码示例（Java / Python / Go / JS 均可）直观说明其用法。\n"
                + "4. 总结：用一句话提炼它的核心价值。\n\n"
                + "字数严格控制在 500 字左右，段落分明，排版精美。";

        String answer;
        try {
            // 15s 超时包裹（仿 AiJudgeService，防止 AI 无限挂起）
            answer = CompletableFuture.supplyAsync(() -> chatModel.generate(prompt))
                    .get(15, TimeUnit.SECONDS);
        } catch (Exception e) {
            // AI 不可用降级：模板介绍（节点描述 + 关联知识点说明），保证学习体验不中断
            log.warn("AI 概念生成失败，返回模板介绍, nodeId: {}", nodeId, e);
            answer = buildTemplateDetail(node);
        }

        // 4. 将生成的内容更新保存到数据库中，完成首次数据落盘缓存
        node.setDetail(answer);
        pathNodeMapper.updateById(node);

        recordLearn(node);
        return answer;
    }

    /**
     * 模板精讲降级：AI 不可用时返回节点描述 + 关联知识点说明
     */
    private String buildTemplateDetail(PathNode node) {
        StringBuilder sb = new StringBuilder();
        sb.append("【").append(node.getNodeName()).append("】\n\n");
        sb.append("阶段描述：").append(node.getNodeDesc() == null ? "无" : node.getNodeDesc()).append("\n");
        if (node.getKnowledgePointId() != null) {
            KnowledgePoint point = knowledgePointMapper.selectById(node.getKnowledgePointId());
            if (point != null) {
                sb.append("\n知识点说明：").append(point.getDescription() == null ? "无" : point.getDescription()).append("\n");
                sb.append("难度：").append(point.getDifficulty()).append("\n");
            }
        }
        sb.append("\n（AI 服务暂时不可用，已展示模板介绍。可在「知识体系」查看该知识点的完整资料、学习资源与关联课程。）");
        return sb.toString();
    }

    /**
     * 学习行为采集：打开节点精讲记 learn（缓存命中与首次生成都记）
     */
    private void recordLearn(PathNode node) {
        try {
            LearningPath path = this.getById(node.getPathId());
            if (path != null) {
                learningRecordService.record(path.getUserId(), "learn",
                        node.getKnowledgePointId(), null, null, null, "学习节点精讲：" + node.getNodeName());
            }
        } catch (Exception e) {
            log.error("节点学习行为采集失败, nodeId: {}", node.getId(), e);
        }
    }
    @Override
    @Transactional(rollbackFor = Exception.class) // 添加事务支持
    public long generateLearningPath(PathGenerateRequest generateRequest, HttpServletRequest request) {
        // 1. 获取并验证当前登录用户
        UserVO loginUser = userService.getLoginUser(request);

        String language = generateRequest.getLanguage();
        String target = generateRequest.getTarget();
        String currentLevel = generateRequest.getCurrentLevel();

        if (StringUtils.isAnyBlank(language, target)) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "学习语言与攻克方向不能为空");
        }

        // 2. 查询该语言知识点清单（Prompt 注入受控词表 + 节点绑定候选集）
        List<KnowledgePoint> languagePoints = knowledgeService.listPointsByLanguage(language);
        StringBuilder pointList = new StringBuilder();
        if (languagePoints != null && !languagePoints.isEmpty()) {
            for (KnowledgePoint p : languagePoints) {
                pointList.append(p.getTag()).append("|").append(p.getName()).append("\n");
            }
        }

        // 3. 组装高强度的 JSON 强制约束 Prompt（防止 AI 误生成具体题目的名字）
        String systemPrompt = "你是一位精通软件工程的技术专家与教育规划师。你的职责是为用户定制一个由 4 个渐进式核心技术概念/知识点组成的宏观路线图。";
        String userPrompt = "用户基本情况：目前拥有【" + currentLevel + "】的基础，想要学习【" + language + "】编程语言，致力于向【" + target + "】方向发展。\n\n"
                + "请为该用户定制 4 个递进的学习路线阶段（节点），并严格遵守以下核心生成规则：\n"
                + "1. 【属性核心要求】：每一个阶段对象的 \"nodeName\" 必须是该语言中一个【宏观的、核心的技术知识点或概念模块】（例如：\"" + language + " 基础语法\"、\"面向对象编程机制\"、\"数据库与持久化连接\" 等）。\n"
                + "2. 【严禁生成练习题】：绝对不要生成具体的编程练习作业或竞赛题目名称（严禁在 \"nodeName\" 中生成诸如 \"A+B问题\"、\"回文字符串检测\"、\"两数之和\" 等具体题目）！\n"
                + "3. 【关联标签泛化】：请为每个阶段分配一个非常简短、通用的英文技术分类标签 \"matchedTag\"（全小写，单个单词为主，如：\"java\"、\"oop\"、\"string\"、\"web\"、\"algorithm\"），用于和题库中的通用题目分类标签进行联动筛选。\n"
                + "4. 【知识点绑定】：下方是与【" + language + "】相关的系统知识库清单（格式：tag|知识点名称）。每个阶段对象必须新增 \"pointTag\" 字段，值必须从清单中【原样复制】一个最贴合该阶段的 tag（禁止自创、禁止改写前缀、禁止修改大小写）；若实在没有贴合的，pointTag 输出空字符串 \"\"。\n"
                + pointList + "\n"
                + "5. 【阶段描述】：阶段描述 \"nodeDesc\" 应该控制在 50 字以内，简明扼要地解释本概念阶段应该掌握哪些宏观知识点，起到学习引导作用。\n\n"
                + "你的输出格式要求极其严格，必须【仅包含】一个规范的 JSON 数组，不需要任何 Markdown 格式包裹标记（绝对不要使用 ```json 或 ``` 标记包裹），直接以 [ 开头，] 结尾。\n"
                + "数组中每个对象的结构如下：\n"
                + "{\n"
                + "  \"nodeName\": \"知识阶段名称，如：面向对象核心机制\",\n"
                + "  \"nodeDesc\": \"本阶段描述，阐述要掌握的宏观概念，50字以内\",\n"
                + "  \"matchedTag\": \"建议匹配的题库分类标签名，全小写，如：oop\",\n"
                + "  \"pointTag\": \"从上方清单原样选取的tag，或空字符串\",\n"
                + "  \"sequence\": 阶段序号，从 1 到 4\n"
                + "}";

        // 4. 调用 AI 获取路线数据（20s 超时包裹；AI 不可用时降级为知识树模板路线，保证功能可用）
        log.info("向AI请求生成路线图，language: {}, target: {}", language, target);
        List<PathNode> pathNodes;
        try {
            String response = CompletableFuture.supplyAsync(() -> chatModel.generate(systemPrompt + "\n" + userPrompt))
                    .get(20, TimeUnit.SECONDS);

            // 5. 清洗 Markdown 杂质 (防止 AI 强行加 ```json 等标记导致解析失败)
            response = response.trim();
            if (response.startsWith("```")) {
                response = response.substring(response.indexOf("["));
            }
            if (response.endsWith("```")) {
                response = response.substring(0, response.lastIndexOf("]") + 1);
            }
            log.info("AI 返回的 JSON 数据: {}", response);

            // 6. 解析并逐节点绑定知识点（降级匹配，绑定失败置 NULL 不阻断生成）
            pathNodes = JSONUtil.toList(response, PathNode.class);
            if (pathNodes == null || pathNodes.isEmpty()) {
                throw new IllegalStateException("AI 未返回有效节点");
            }
            for (PathNode node : pathNodes) {
                node.setKnowledgePointId(resolvePointId(languagePoints, node));
            }
        } catch (Exception e) {
            // AI 超时/异常/格式错误统一降级：按知识树学习顺序生成模板路线（节点直接绑定知识点）
            log.warn("AI 路线生成失败，降级为模板路线: {}", e.getMessage());
            pathNodes = buildTemplateNodes(languagePoints);
        }

        if (pathNodes == null || pathNodes.isEmpty()) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "路径生成失败，请稍后重试");
        }

        return persistGeneratedPath(loginUser.getId(), language, target, pathNodes);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public long generateTemplatePath(Long userId, String language, String target) {
        List<KnowledgePoint> languagePoints = knowledgeService.listPointsByLanguage(language);
        List<PathNode> pathNodes = buildTemplateNodes(languagePoints);
        if (pathNodes == null || pathNodes.isEmpty()) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "知识库暂无该语言的知识点，无法生成路线");
        }
        log.info("知识树模板生成路线, userId: {}, language: {}, target: {}", userId, language, target);
        return persistGeneratedPath(userId, language, target, pathNodes);
    }

    /**
     * 路线落库公共流程：掌握度初始化 → 归档旧 active 路线 → 保存主表与节点（同事务）
     */
    private long persistGeneratedPath(Long userId, String language, String target, List<PathNode> pathNodes) {
        // 掌握度初始化：绑定知识点且当前掌握度已达标的节点，生成即标记已完成（测评结果即时反映到路线）
        int masteredInit = 0;
        List<Long> boundPointIds = pathNodes.stream().map(PathNode::getKnowledgePointId)
                .filter(Objects::nonNull).distinct().toList();
        if (!boundPointIds.isEmpty()) {
            Map<Long, Integer> masteryMap = masteryMapper.selectList(new QueryWrapper<UserKnowledgeMastery>()
                            .eq("user_id", userId).in("knowledge_point_id", boundPointIds))
                    .stream().collect(Collectors.toMap(UserKnowledgeMastery::getKnowledgePointId,
                            m -> m.getMasteryLevel() == null ? 0 : m.getMasteryLevel(), (a, b) -> a));
            for (PathNode node : pathNodes) {
                Integer mastery = masteryMap.get(node.getKnowledgePointId());
                if (mastery != null && mastery >= 70) {
                    node.setStatus(2); // 已掌握
                    masteredInit++;
                }
            }
        }

        // 归档旧 active 路线（同事务），记 manual 调整记录
        List<LearningPath> oldPaths = this.baseMapper.selectList(new QueryWrapper<LearningPath>()
                .eq("user_id", userId).eq("status", "active"));
        for (LearningPath old : oldPaths) {
            pathAdjustService.archiveAndRecord(old, "重新生成了新的学习路线，旧路线自动归档");
        }

        // 保存路径主表
        LearningPath learningPath = new LearningPath();
        learningPath.setUserId(userId);
        learningPath.setName(language + " + " + target + " 自定义路线");
        learningPath.setLanguage(language);
        learningPath.setTarget(target);
        learningPath.setStatus("active");
        learningPath.setProgress(pathNodes.isEmpty() ? 0
                : (int) Math.round(100.0 * masteredInit / pathNodes.size()));
        this.save(learningPath);

        // 保存明细节点表
        Long pathId = learningPath.getId();
        for (PathNode node : pathNodes) {
            node.setPathId(pathId);
            if (node.getStatus() == null) {
                node.setStatus(0); // 初始状态为 0 - 未开始（已掌握节点在上一步置 2）
            }
            pathNodeMapper.insert(node);
        }

        return pathId;
    }

    /** 每个主题纳入一个入口，并先安排入口依赖的同语言知识点。 */
    private List<PathNode> buildTemplateNodes(List<KnowledgePoint> languagePoints) {
        if (languagePoints.isEmpty()) {
            return List.of();
        }
        Map<Long, KnowledgePoint> pointMap = languagePoints.stream()
                .collect(Collectors.toMap(KnowledgePoint::getId, Function.identity()));
        Map<Long, List<Long>> prerequisites = knowledgeRelationMapper.selectList(new QueryWrapper<KnowledgeRelation>()
                        .eq("relation_type", "prerequisite")
                        .in("child_point_id", pointMap.keySet()).in("parent_point_id", pointMap.keySet())
                        .orderByAsc("parent_point_id"))
                .stream().collect(Collectors.groupingBy(KnowledgeRelation::getChildPointId,
                        Collectors.mapping(KnowledgeRelation::getParentPointId, Collectors.toList())));
        Set<Long> seenCategories = new HashSet<>();
        Set<Long> visiting = new HashSet<>();
        Set<Long> ordered = new LinkedHashSet<>();
        for (KnowledgePoint point : languagePoints) {
            if (seenCategories.add(point.getCategoryId())) {
                addWithPrerequisites(point.getId(), prerequisites, visiting, ordered);
            }
        }

        List<PathNode> nodes = new ArrayList<>(ordered.size());
        for (Long pointId : ordered) {
            KnowledgePoint point = pointMap.get(pointId);
            PathNode node = new PathNode();
            node.setNodeName(point.getName());
            node.setNodeDesc(point.getDescription() == null
                    ? "掌握「" + point.getName() + "」的核心概念与应用"
                    : point.getDescription());
            node.setMatchedTag(suffixOfTag(point.getTag()));
            node.setKnowledgePointId(point.getId());
            node.setSequence(nodes.size() + 1);
            nodes.add(node);
        }
        return nodes;
    }

    private void addWithPrerequisites(Long pointId, Map<Long, List<Long>> prerequisites,
                                      Set<Long> visiting, Set<Long> ordered) {
        if (ordered.contains(pointId)) {
            return;
        }
        if (!visiting.add(pointId)) {
            throw new BusinessException(ErrorCode.OPERATION_ERROR, "知识点先修关系存在循环，暂时无法生成路线");
        }
        for (Long prerequisiteId : prerequisites.getOrDefault(pointId, List.of())) {
            addWithPrerequisites(prerequisiteId, prerequisites, visiting, ordered);
        }
        visiting.remove(pointId);
        ordered.add(pointId);
    }

    /**
     * 知识点 tag 的冒号后缀（作题库联动标签）
     */
    private String suffixOfTag(String tag) {
        if (tag == null || tag.isBlank()) {
            return "";
        }
        int idx = tag.lastIndexOf(":");
        return idx >= 0 ? tag.substring(idx + 1) : tag;
    }

    /**
     * 知识点绑定降级匹配（候选集限定当前语言，防跨语言串绑）
     * ①pointTag 全等 ②pointTag = tag 冒号后缀 ③matchedTag = 冒号后缀
     * ④matchedTag 命中 name 且唯一 ⑤matchedTag 命中 tag 含（多候选取 sort 最小）
     * 全败返回 NULL，不阻断路线生成
     */
    private Long resolvePointId(List<KnowledgePoint> candidates, PathNode node) {
        if (candidates == null || candidates.isEmpty()) {
            return null;
        }
        String pointTag = node.getPointTag();
        String matchedTag = node.getMatchedTag();

        if (StringUtils.isNotBlank(pointTag)) {
            String target = pointTag.trim().toLowerCase(Locale.ROOT);
            for (KnowledgePoint p : candidates) {
                if (p.getTag() != null && p.getTag().toLowerCase(Locale.ROOT).equals(target)) {
                    return p.getId();
                }
            }
            // AI 漏写前缀：按冒号后缀匹配
            for (KnowledgePoint p : candidates) {
                String tag = p.getTag();
                if (tag != null && tag.contains(":")
                        && tag.substring(tag.lastIndexOf(":") + 1).toLowerCase(Locale.ROOT).equals(target)) {
                    return p.getId();
                }
            }
        }
        if (StringUtils.isNotBlank(matchedTag)) {
            String word = matchedTag.trim().toLowerCase(Locale.ROOT);
            for (KnowledgePoint p : candidates) {
                String tag = p.getTag();
                if (tag != null && tag.contains(":")
                        && tag.substring(tag.lastIndexOf(":") + 1).toLowerCase(Locale.ROOT).equals(word)) {
                    return p.getId();
                }
            }
            List<KnowledgePoint> nameHits = candidates.stream()
                    .filter(p -> p.getName() != null && p.getName().toLowerCase(Locale.ROOT).contains(word))
                    .toList();
            if (nameHits.size() == 1) {
                return nameHits.get(0).getId();
            }
            List<KnowledgePoint> tagHits = candidates.stream()
                    .filter(p -> p.getTag() != null && p.getTag().toLowerCase(Locale.ROOT).contains(word))
                    .sorted((a, b) -> Integer.compare(
                            a.getSort() == null ? 0 : a.getSort(),
                            b.getSort() == null ? 0 : b.getSort()))
                    .toList();
            if (!tagHits.isEmpty()) {
                return tagHits.get(0).getId();
            }
        }
        return null;
    }

    @Override
    public List<PathNode> listNodesByPathId(long pathId) {
        if (pathId <= 0) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR);
        }
        QueryWrapper<PathNode> queryWrapper = new QueryWrapper<>();
        queryWrapper.eq("path_id", pathId);
        queryWrapper.orderByAsc("sequence");
        return pathNodeMapper.selectList(queryWrapper);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean updateNodeStatus(long nodeId, int status, Long userId) {
        if (nodeId <= 0 || (status < 0 || status > 2)) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR);
        }
        PathNode node = pathNodeMapper.selectById(nodeId);
        if (node == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND_ERROR, "路线节点不存在");
        }
        LearningPath path = requireOwnedPath(node, userId);
        if (!"active".equals(path.getStatus())) {
            throw new BusinessException(ErrorCode.OPERATION_ERROR, "路线已归档，请刷新当前路线");
        }
        // 手动完成时先检查同路线的前置阶段。
        if (status == 2) {
            List<PathNode> siblings = pathNodeMapper.selectList(new QueryWrapper<PathNode>()
                    .eq("path_id", node.getPathId()).orderByAsc("sequence"));
            for (PathNode sib : siblings) {
                if (sib.getSequence() != null && node.getSequence() != null
                        && sib.getSequence() < node.getSequence()
                        && sib.getStatus() != null && sib.getStatus() != 2) {
                    throw new BusinessException(ErrorCode.OPERATION_ERROR, "请先完成前置阶段「" + sib.getNodeName() + "」");
                }
            }
        }
        node.setStatus(status);
        boolean updated = pathNodeMapper.updateById(node) > 0;
        if (updated) {
            pathAdjustService.recalcProgress(node.getPathId());
        }
        return updated;
    }

    @Override
    public PathVO getMyActivePath(Long userId) {
        LearningPath path = this.baseMapper.selectOne(new QueryWrapper<LearningPath>()
                .eq("user_id", userId).eq("status", "active").orderByDesc("id").last("LIMIT 1"));
        if (path == null) {
            return null;
        }
        PathVO vo = new PathVO();
        vo.setPathId(path.getId());
        vo.setName(path.getName());
        vo.setLanguage(path.getLanguage());
        vo.setTarget(path.getTarget());
        vo.setStatus(path.getStatus());
        vo.setProgress(path.getProgress());

        List<PathNode> nodes = pathNodeMapper.selectList(new QueryWrapper<PathNode>()
                .eq("path_id", path.getId()).orderByAsc("sequence"));

        // 批量组装关联知识点与当前用户掌握度
        List<Long> pointIds = nodes.stream().map(PathNode::getKnowledgePointId)
                .filter(Objects::nonNull).distinct().toList();
        Map<Long, KnowledgePoint> pointMap = pointIds.isEmpty() ? Map.of()
                : knowledgePointMapper.selectBatchIds(pointIds).stream()
                .collect(Collectors.toMap(KnowledgePoint::getId, Function.identity(), (a, b) -> a));
        Map<Long, UserKnowledgeMastery> masteryMap = pointIds.isEmpty() ? Map.of()
                : masteryMapper.selectList(new QueryWrapper<UserKnowledgeMastery>()
                .eq("user_id", userId).in("knowledge_point_id", pointIds))
                .stream().collect(Collectors.toMap(UserKnowledgeMastery::getKnowledgePointId, m -> m, (a, b) -> a));

        for (PathNode node : nodes) {
            PathVO.PathNodeVO nv = new PathVO.PathNodeVO();
            nv.setId(node.getId());
            nv.setNodeName(node.getNodeName());
            nv.setNodeDesc(node.getNodeDesc());
            nv.setMatchedTag(node.getMatchedTag());
            nv.setSequence(node.getSequence());
            nv.setStatus(node.getStatus());

            KnowledgePoint point = pointMap.get(node.getKnowledgePointId());
            if (point != null) {
                PathVO.PointBriefVO pv = new PathVO.PointBriefVO();
                pv.setId(point.getId());
                pv.setTag(point.getTag());
                pv.setName(point.getName());
                pv.setDifficulty(point.getDifficulty());
                UserKnowledgeMastery mastery = masteryMap.get(point.getId());
                if (mastery != null) {
                    pv.setMasteryLevel(mastery.getMasteryLevel());
                    pv.setLevel(levelOf(mastery.getMasteryLevel()));
                }
                nv.setPoint(pv);
            }
            vo.getNodes().add(nv);
        }
        return vo;
    }

    @Override
    public List<AdjustmentRecordVO> listAdjustments(Long pathId, Long userId) {
        LearningPath path = this.getById(pathId);
        if (path == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND_ERROR, "路线不存在");
        }
        if (!path.getUserId().equals(userId)) {
            throw new BusinessException(ErrorCode.FORBIDDEN_ERROR, "无权访问该路线");
        }
        return pathAdjustService.listByPath(pathId).stream().map(r -> {
            AdjustmentRecordVO avo = new AdjustmentRecordVO();
            avo.setId(r.getId());
            avo.setPathId(r.getPathId());
            avo.setReasonType(r.getReasonType());
            avo.setTriggerBy(r.getTriggerBy());
            avo.setReason(r.getReason());
            avo.setBeforeSnapshot(r.getBeforeSnapshot());
            avo.setAfterSnapshot(r.getAfterSnapshot());
            avo.setCreateTime(r.getCreateTime());
            return avo;
        }).toList();
    }

    private LearningPath requireOwnedPath(PathNode node, Long userId) {
        LearningPath path = this.getById(node.getPathId());
        if (path == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND_ERROR, "学习路线不存在");
        }
        if (userId == null || !userId.equals(path.getUserId())) {
            throw new BusinessException(ErrorCode.NO_AUTH_ERROR, "无权操作该路线节点");
        }
        return path;
    }

    private static String levelOf(Integer mastery) {
        if (mastery == null) {
            return null;
        }
        return mastery >= 70 ? "L3" : (mastery >= 40 ? "L2" : "L1");
    }
}
