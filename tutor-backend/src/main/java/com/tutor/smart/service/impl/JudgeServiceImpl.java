package com.tutor.smart.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.tutor.smart.common.BusinessException;
import com.tutor.smart.common.ErrorCode;
import com.tutor.smart.mapper.LearningPathMapper;
import com.tutor.smart.mapper.PathNodeMapper;
import com.tutor.smart.mapper.ProblemKnowledgeMapper;
import com.tutor.smart.mapper.CodeSubmissionMapper; // 💡 引入我们新写的持久层 Mapper
import com.tutor.smart.mapper.JudgeRecordMapper;
import com.tutor.smart.model.dto.SubmitQueryRequest; // 💡 引入分页 DTO
import com.tutor.smart.model.dto.SubmitRequest;
import com.tutor.smart.model.entity.LearningPath;
import com.tutor.smart.model.entity.PathNode;
import com.tutor.smart.model.entity.Problem;
import com.tutor.smart.model.entity.ProblemKnowledge;
import com.tutor.smart.model.entity.CodeSubmission; // 💡 引入提交历史实体
import com.tutor.smart.model.entity.JudgeRecord;
import com.tutor.smart.model.vo.JudgeRecordVO;
import com.tutor.smart.model.vo.SubmitVO;
import com.tutor.smart.model.vo.UserVO;
import com.tutor.smart.sandbox.CodeSandbox;
import com.tutor.smart.sandbox.model.ExecuteCodeRequest;
import com.tutor.smart.sandbox.model.ExecuteCodeResponse;
import com.tutor.smart.service.JudgeService;
import com.tutor.smart.service.LearningRecordService;
import com.tutor.smart.service.MasteryService;
import com.tutor.smart.service.NotificationService;
import com.tutor.smart.service.PathAdjustService;
import com.tutor.smart.service.ProblemService;
import com.tutor.smart.service.UserService;
import com.tutor.smart.service.WrongBookService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

/**
 * 判题核心服务实现类（全面集成历史数据持久化与分页大屏）
 */
@Service
@Slf4j
public class JudgeServiceImpl implements JudgeService {

    /** 判题状态码 → 文案 */
    private static final java.util.Map<Integer, String> STATUS_TEXT = java.util.Map.of(
            0, "通过 (AC)",
            1, "答案错误 (WA)",
            2, "编译错误 (CE)",
            3, "运行异常 (RE)",
            4, "运行超时 (TLE)");

    @Autowired
    private ProblemService problemService;

    @Autowired
    private UserService userService;

    @Autowired
    private CodeSandbox codeSandbox;

    @Autowired
    private LearningPathMapper learningPathMapper;

    @Autowired
    private PathNodeMapper pathNodeMapper;

    // 💡 注入提交历史数据的 Mapper 数据库操作接口
    @Autowired
    private CodeSubmissionMapper codeSubmissionMapper;

    @Autowired
    private JudgeRecordMapper judgeRecordMapper;

    @Autowired
    private NotificationService notificationService;

    @Autowired
    private PathAdjustService pathAdjustService;

    @Autowired
    private LearningRecordService learningRecordService;

    @Autowired
    private ProblemKnowledgeMapper problemKnowledgeMapper;

    @Autowired
    private WrongBookService wrongBookService;

    @Autowired
    private MasteryService masteryService;

    @Override
    @Transactional(rollbackFor = Exception.class) // 支持事务，防止进度更新出错不回滚
    public SubmitVO submitAndJudge(SubmitRequest submitRequest, HttpServletRequest request) {
        // 1. 获取当前登录用户和题目明细
        UserVO loginUser = userService.getLoginUser(request);
        Problem problem = problemService.getById(submitRequest.getProblemId());
        if (problem == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND_ERROR, "题目不存在");
        }

        // 2. 构造请求，调用安全代码沙箱进行执行（阶段7：时间/内存限制随题目下发，不再由沙箱硬编码）
        ExecuteCodeRequest sandboxRequest = ExecuteCodeRequest.builder()
                .code(submitRequest.getCode())
                .inputCase(problem.getInputCase())
                .language(submitRequest.getLanguage())
                .timeLimitMs(problem.getTimeLimitMs())
                .memoryLimitMb(problem.getMemoryLimitMb())
                .build();

        log.info("开始调用沙箱编译运行用户代码... problemId: {}", problem.getId());
        ExecuteCodeResponse sandboxResponse = codeSandbox.executeCode(sandboxRequest);
        log.info("沙箱运行结束，状态码: {}", sandboxResponse.getStatus());

        // 3. 构建返回实体
        SubmitVO submitVO = new SubmitVO();
        submitVO.setStatus(sandboxResponse.getStatus());
        submitVO.setOutput(sandboxResponse.getOutput());
        submitVO.setExpectedOutput(problem.getOutputCase());
        submitVO.setErrorMsg(sandboxResponse.getErrorMsg());
        submitVO.setRunTime(sandboxResponse.getRunTime());
        submitVO.setNodeUpdated(false);

        // 4. 比对结果（如果沙箱自身运行无异常，状态为 0 开启比对）
        if (sandboxResponse.getStatus() == 0) {
            String actualOutput = sandboxResponse.getOutput();
            String expectedOutput = problem.getOutputCase();

            // 健壮性比对：标准输出/期望输出都可能为空串；统一换行后再比
            String actualClean = StringUtils.defaultString(actualOutput).trim().replace("\r\n", "\n");
            String expectedClean = StringUtils.defaultString(expectedOutput).trim().replace("\r\n", "\n");

            if (actualClean.equals(expectedClean)) {
                submitVO.setStatus(0); // 0 - AC 通过
                log.info("用户代码评测通过 (Accepted)！");

                // 5. 核心探针：尝试更新用户的路线图节点进度
                tryUpdateUserProgress(loginUser.getId(), resolvePointIds(problem.getId()), problem.getTags(), submitVO);

            } else {
                submitVO.setStatus(1); // 1 - WA 答案错误
                log.info("用户代码评测未通过 (Wrong Answer)！");
            }
        }

        // 🌟 核心升级：将每一次的代码评测结果，持久化写入数据库中进行落盘存档 [2]
        CodeSubmission codeSubmission = new CodeSubmission();
        codeSubmission.setUserId(loginUser.getId());
        codeSubmission.setProblemId(submitRequest.getProblemId());
        codeSubmission.setLanguage(submitRequest.getLanguage());
        codeSubmission.setCode(submitRequest.getCode());
        codeSubmission.setStatus(submitVO.getStatus()); // 对应 AC、WA、CE、RE 等状态
        codeSubmission.setErrorMsg(submitVO.getErrorMsg());
        codeSubmission.setRunTime(submitVO.getRunTime());

        codeSubmissionMapper.insert(codeSubmission); // 数据库新增提交历史记录 [2]
        log.info("💾 数据落盘：成功将本次提交记录持久化至数据库，提交 ID: {}", codeSubmission.getId());
        submitVO.setId(codeSubmission.getId());
        submitVO.setTimeLimitMs(problem.getTimeLimitMs());
        submitVO.setMemoryLimitMb(problem.getMemoryLimitMb());

        // 阶段7：判题明细落 judge_record。当前题库每题单测试点，故固定写入 1 条；
        // 表结构已按多测试点设计，阶段8 扩题库时只需在此处改为循环。
        try {
            JudgeRecord judgeRecord = new JudgeRecord();
            judgeRecord.setSubmissionId(codeSubmission.getId());
            judgeRecord.setTestcaseNo(1);
            judgeRecord.setTestcaseTotal(1);
            judgeRecord.setInput(problem.getInputCase());
            judgeRecord.setExpected(problem.getOutputCase());
            judgeRecord.setActual(sandboxResponse.getOutput());
            judgeRecord.setStatus(submitVO.getStatus());
            judgeRecord.setErrorMsg(submitVO.getErrorMsg());
            judgeRecord.setTimeMs(submitVO.getRunTime());
            judgeRecord.setMemoryKb(sandboxResponse.getRunMemory() == null ? null : sandboxResponse.getRunMemory() / 1024);
            judgeRecordMapper.insert(judgeRecord);
        } catch (Exception e) {
            log.error("判题明细落库失败（不阻断判题结果）, submissionId: {}", codeSubmission.getId(), e);
        }

        // 阶段5 钩子（全部 try/catch 兜底，绝不阻断判题结果返回）
        boolean accepted = submitVO.getStatus() != null && submitVO.getStatus() == 0;
        try {
            // 5.1 题目统计列增量
            UpdateWrapper<Problem> statsUpdate = new UpdateWrapper<>();
            statsUpdate.eq("id", problem.getId()).setSql("submit_count = submit_count + 1");
            if (accepted) {
                statsUpdate.setSql("accepted_count = accepted_count + 1");
            }
            problemService.update(statsUpdate);
        } catch (Exception e) {
            log.error("题目统计列更新失败, problemId: {}", problem.getId(), e);
        }

        try {
            // 5.2 错题本联动：WA 记错（次数+1），AC 标记已掌握
            if (accepted) {
                wrongBookService.markMasteredByQuestion(loginUser.getId(), "code", problem.getId());
            } else {
                wrongBookService.recordWrong(loginUser.getId(), "code", problem.getId());
            }
        } catch (Exception e) {
            log.error("错题本联动失败, problemId: {}", problem.getId(), e);
        }

        // 5.3 题目-知识点归因 + 行为记录 + 掌握度行为重算（AC/WA 均参与）
        List<Long> pointIds = resolvePointIds(problem.getId());
        String resultText = switch (submitVO.getStatus()) {
            case 0 -> "AC";
            case 1 -> "WA";
            case 2 -> "CE";
            case 3 -> "RE";
            case 4 -> "TLE";
            default -> "提交";
        };
        List<Long> recordIds = new ArrayList<>();
        for (Long pointId : pointIds) {
            Long recordId = learningRecordService.record(loginUser.getId(), "code", pointId, null,
                    problem.getId(), null, resultText + "：" + problem.getTitle());
            if (recordId != null) {
                recordIds.add(recordId);
            }
        }
        if (!recordIds.isEmpty()) {
            try {
                masteryService.recalcByBehavior(loginUser.getId(), recordIds);
            } catch (Exception e) {
                log.warn("判题后掌握度重算失败（不阻断）, userId: {}, problemId: {}", loginUser.getId(), problem.getId(), e);
            }
        }

        // 5.4 阶段7：站内通知。判题是全系统信号最强的时刻，这里产出"首次通过"与"路线解锁"两类事件
        try {
            if (accepted && isFirstAccept(loginUser.getId(), problem.getId(), codeSubmission.getId())) {
                notificationService.push(loginUser.getId(), NotificationService.TYPE_ACHIEVEMENT,
                        "首次通过：" + problem.getTitle(),
                        "你已首次通过该题（" + submitRequest.getLanguage() + "），继续保持节奏。",
                        "/workspace/problems/" + problem.getId());
            }
            if (Boolean.TRUE.equals(submitVO.getNodeUpdated())) {
                notificationService.push(loginUser.getId(), NotificationService.TYPE_LEARNING,
                        "路线节点已完成：" + submitVO.getUpdatedNodeName(),
                        "本次通过自动推进了你的学习路线，去看看下一个节点。",
                        "/workspace/roadmap");
            }
        } catch (Exception e) {
            log.error("判题后站内通知推送失败（不阻断）, userId: {}", loginUser.getId(), e);
        }

        return submitVO;
    }

    /**
     * 🌟 阶段7：查询某次提交的逐测试点判题明细
     */
    @Override
    public List<JudgeRecordVO> listJudgeDetail(Long submissionId, HttpServletRequest request) {
        if (submissionId == null || submissionId <= 0) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "提交编号不合法");
        }
        UserVO loginUser = userService.getLoginUser(request);

        CodeSubmission submission = codeSubmissionMapper.selectById(submissionId);
        if (submission == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND_ERROR, "提交记录不存在");
        }
        if (!"admin".equals(loginUser.getRole()) && !submission.getUserId().equals(loginUser.getId())) {
            throw new BusinessException(ErrorCode.NO_AUTH_ERROR, "无权查看他人的判题明细");
        }

        List<JudgeRecord> rows = judgeRecordMapper.selectList(new QueryWrapper<JudgeRecord>()
                .eq("submission_id", submissionId).orderByAsc("testcase_no"));
        return rows.stream().map(row -> {
            JudgeRecordVO vo = new JudgeRecordVO();
            BeanUtils.copyProperties(row, vo);
            vo.setStatusText(STATUS_TEXT.getOrDefault(row.getStatus(), "未知"));
            return vo;
        }).toList();
    }

    /**
     * 本次 AC 之前该用户是否从未通过这道题（用于"首次通过"成就通知）
     */
    private boolean isFirstAccept(Long userId, Long problemId, Long currentSubmissionId) {
        QueryWrapper<CodeSubmission> wrapper = new QueryWrapper<>();
        wrapper.eq("user_id", userId).eq("problem_id", problemId).eq("status", 0)
                .ne("id", currentSubmissionId);
        return codeSubmissionMapper.selectCount(wrapper) == 0;
    }

    /**
     * 题目关联知识点（problem_knowledge；无映射时为空列表）
     */
    private List<Long> resolvePointIds(Long problemId) {
        QueryWrapper<ProblemKnowledge> wrapper = new QueryWrapper<>();
        wrapper.eq("problem_id", problemId);
        List<ProblemKnowledge> rows = problemKnowledgeMapper.selectList(wrapper);
        if (rows == null || rows.isEmpty()) {
            return List.of();
        }
        return rows.stream().map(ProblemKnowledge::getKnowledgePointId)
                .filter(id -> id != null).distinct().toList();
    }

    /**
     * 🌟 新增：分页获取个人或全局的代码提交与评测历史记录 [2]
     */
    @Override
    public Page<SubmitVO> listSubmitByPage(SubmitQueryRequest queryRequest, HttpServletRequest request) {
        // 1. 获取并验证当前登录用户
        UserVO loginUser = userService.getLoginUser(request);

        int current = queryRequest.getCurrent();
        int pageSize = queryRequest.getPageSize();

        Page<CodeSubmission> submitPage = new Page<>(current, pageSize);
        QueryWrapper<CodeSubmission> queryWrapper = new QueryWrapper<>();

        // 2. 权限判定：学生仅能查看自己的做题历史；管理员有权限查看所有人提交的历史 [2]
        if (!"admin".equals(loginUser.getRole())) {
            queryWrapper.eq("user_id", loginUser.getId());
        }
        if (queryRequest.getProblemId() != null && queryRequest.getProblemId() > 0) {
            queryWrapper.eq("problem_id", queryRequest.getProblemId());
        }
        if (StringUtils.isNotBlank(queryRequest.getLanguage())) {
            queryWrapper.eq("language", queryRequest.getLanguage().toLowerCase());
        }
        if (queryRequest.getStatus() != null) {
            queryWrapper.eq("status", queryRequest.getStatus());
        }
        // 按提交创建时间逆序排列，让最新的提交顶在最上面
        queryWrapper.orderByDesc("create_time");

        // 3. 执行 MyBatis-Plus 分页物理查询
        Page<CodeSubmission> resultPage = codeSubmissionMapper.selectPage(submitPage, queryWrapper);

        // 4. 将查出来的数据库记录，映射组装为 VO 包装的分页数据返回给前端展示 [2]
        Page<SubmitVO> voPage = new Page<>(current, pageSize, resultPage.getTotal());
        List<SubmitVO> voList = resultPage.getRecords().stream().map(record -> {
            SubmitVO vo = new SubmitVO();
            BeanUtils.copyProperties(record, vo);

            // 💡 直接重用已注入的 problemService 动态填充题目标题
            Problem problem = problemService.getById(record.getProblemId());
            if (problem != null) {
                vo.setProblemTitle(problem.getTitle());
            }
            return vo;
        }).toList();

        voPage.setRecords(voList);
        return voPage;
    }

    /**
     * 智能匹配并更新路线图进度（阶段5：优先按题目关联知识点匹配节点，回退原 matched_tag 匹配；
     * 仅匹配 active 路线；行为记录已统一在 submitAndJudge 收尾处处理）
     */
    private void tryUpdateUserProgress(Long userId, List<Long> pointIds, String problemTags, SubmitVO submitVO) {
        // 1. 查找用户当前进行中的路线（仅 active，archived 不再参与匹配）
        QueryWrapper<LearningPath> pathQuery = new QueryWrapper<>();
        pathQuery.eq("user_id", userId).eq("status", "active");
        List<LearningPath> paths = learningPathMapper.selectList(pathQuery);
        if (paths == null || paths.isEmpty()) {
            return;
        }

        for (LearningPath path : paths) {
            PathNode targetNode = null;

            // 2a. 优先：题目关联知识点（problem_knowledge）匹配未完成节点
            if (pointIds != null && !pointIds.isEmpty()) {
                QueryWrapper<PathNode> pointQuery = new QueryWrapper<>();
                pointQuery.eq("path_id", path.getId())
                        .in("knowledge_point_id", pointIds)
                        .ne("status", 2)
                        .orderByAsc("sequence")
                        .last("LIMIT 1");
                targetNode = pathNodeMapper.selectOne(pointQuery);
            }

            // 2b. 回退：原 tags ↔ matched_tag 匹配
            if (targetNode == null && StringUtils.isNotBlank(problemTags)) {
                String[] tags = problemTags.split(",");
                for (String tag : tags) {
                    QueryWrapper<PathNode> tagQuery = new QueryWrapper<>();
                    tagQuery.eq("path_id", path.getId())
                            .eq("matched_tag", tag.trim())
                            .ne("status", 2)
                            .orderByAsc("sequence")
                            .last("LIMIT 1");
                    targetNode = pathNodeMapper.selectOne(tagQuery);
                    if (targetNode != null) {
                        break;
                    }
                }
            }

            if (targetNode != null) {
                // 3. 联动成功：将节点状态更新为 2 (已完成) 并重算路线进度
                targetNode.setStatus(2);
                pathNodeMapper.updateById(targetNode);
                pathAdjustService.recalcProgress(path.getId());

                submitVO.setNodeUpdated(true);
                submitVO.setUpdatedNodeName(targetNode.getNodeName());
                log.info("联动成功：已将路线图阶段【{}】的状态自动变更为已完成！", targetNode.getNodeName());
                return; // 每次通关更新一个匹配节点即可
            }
        }
    }
}