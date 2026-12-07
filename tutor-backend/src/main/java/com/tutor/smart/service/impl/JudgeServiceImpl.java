package com.tutor.smart.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.tutor.smart.common.BusinessException;
import com.tutor.smart.common.ErrorCode;
import com.tutor.smart.mapper.LearningPathMapper;
import com.tutor.smart.mapper.PathNodeMapper;
import com.tutor.smart.mapper.ProblemKnowledgeMapper;
import com.tutor.smart.mapper.ProblemTestCaseMapper;
import com.tutor.smart.mapper.CodeSubmissionMapper; // 💡 引入我们新写的持久层 Mapper
import com.tutor.smart.mapper.JudgeRecordMapper;
import com.tutor.smart.model.dto.SubmitQueryRequest; // 💡 引入分页 DTO
import com.tutor.smart.model.dto.SubmitRequest;
import com.tutor.smart.model.entity.LearningPath;
import com.tutor.smart.model.entity.PathNode;
import com.tutor.smart.model.entity.Problem;
import com.tutor.smart.model.entity.ProblemKnowledge;
import com.tutor.smart.model.entity.ProblemTestCase;
import com.tutor.smart.model.entity.CodeSubmission; // 💡 引入提交历史实体
import com.tutor.smart.model.entity.JudgeRecord;
import com.tutor.smart.model.vo.JudgeRecordVO;
import com.tutor.smart.model.vo.SubmitVO;
import com.tutor.smart.model.vo.UserVO;
import com.tutor.smart.sandbox.CodeSandbox;
import com.tutor.smart.sandbox.model.ExecuteCodeBatchResponse;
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
import java.util.Objects;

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
    private ProblemTestCaseMapper problemTestCaseMapper;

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

        List<ProblemTestCase> hiddenCases = problemTestCaseMapper.selectList(
                new QueryWrapper<ProblemTestCase>().eq("problem_id", problem.getId()).orderByAsc("case_order"));
        List<TestCase> testCases = new ArrayList<>();
        testCases.add(new TestCase(problem.getInputCase(), problem.getOutputCase(), false));
        for (ProblemTestCase hidden : hiddenCases) {
            testCases.add(new TestCase(hidden.getInputCase(), hidden.getExpectedOutput(), true));
        }
        ExecuteCodeRequest sandboxRequest = ExecuteCodeRequest.builder()
                .code(submitRequest.getCode())
                .language(submitRequest.getLanguage())
                .timeLimitMs(problem.getTimeLimitMs())
                .memoryLimitMb(problem.getMemoryLimitMb())
                .build();
        ExecuteCodeBatchResponse sandboxBatch = codeSandbox.executeCases(sandboxRequest,
                testCases.stream().map(TestCase::input).toList());
        List<JudgeRecord> judgeRecords = evaluateCases(testCases, sandboxBatch);
        SubmitVO submitVO = summarize(problem, testCases.size(), sandboxBatch.compileError(), judgeRecords);

        List<Long> pointIds = resolvePointIds(problem.getId());
        if (submitVO.getStatus() == 0) {
            tryUpdateUserProgress(loginUser.getId(), pointIds, problem.getTags(), submitVO);
        }

        CodeSubmission codeSubmission = new CodeSubmission();
        codeSubmission.setUserId(loginUser.getId());
        codeSubmission.setProblemId(problem.getId());
        codeSubmission.setLanguage(submitRequest.getLanguage());
        codeSubmission.setCode(submitRequest.getCode());
        codeSubmission.setStatus(submitVO.getStatus());
        codeSubmission.setErrorMsg(submitVO.getErrorMsg());
        codeSubmission.setRunTime(submitVO.getRunTime());
        codeSubmissionMapper.insert(codeSubmission);
        submitVO.setId(codeSubmission.getId());

        for (JudgeRecord judgeRecord : judgeRecords) {
            judgeRecord.setSubmissionId(codeSubmission.getId());
            judgeRecordMapper.insert(judgeRecord);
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
                        "/problems/" + problem.getId());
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

    private List<JudgeRecord> evaluateCases(List<TestCase> cases, ExecuteCodeBatchResponse batch) {
        if (batch.compileError() != null) {
            return List.of();
        }
        List<JudgeRecord> records = new ArrayList<>(cases.size());
        for (int i = 0; i < cases.size(); i++) {
            TestCase test = cases.get(i);
            ExecuteCodeResponse run = batch.results().get(i);
            int status = run.getStatus();
            if (status == 0 && !normalizedOutput(run.getOutput()).equals(normalizedOutput(test.expected()))) {
                status = 1;
            }

            JudgeRecord record = new JudgeRecord();
            record.setTestcaseNo(i + 1);
            record.setTestcaseTotal(cases.size());
            record.setHidden(test.hidden());
            record.setInput(test.input());
            record.setExpected(test.expected());
            record.setActual(StringUtils.abbreviate(run.getOutput(), 16_000));
            record.setStatus(status);
            record.setErrorMsg(run.getErrorMsg());
            record.setTimeMs(run.getRunTime());
            record.setMemoryKb(run.getRunMemory() == null ? null : run.getRunMemory() / 1024);
            records.add(record);
        }
        return records;
    }

    private SubmitVO summarize(Problem problem, int total, ExecuteCodeResponse compileError, List<JudgeRecord> records) {
        SubmitVO result = new SubmitVO();
        result.setProblemId(problem.getId());
        result.setTimeLimitMs(problem.getTimeLimitMs());
        result.setMemoryLimitMb(problem.getMemoryLimitMb());
        result.setNodeUpdated(false);
        result.setTestcaseTotal(total);
        result.setTestcasePassed((int) records.stream().filter(record -> record.getStatus() == 0).count());
        if (compileError != null) {
            result.setStatus(compileError.getStatus());
            result.setErrorMsg(compileError.getErrorMsg());
            return result;
        }

        JudgeRecord sample = records.get(0);
        result.setOutput(sample.getActual());
        result.setExpectedOutput(sample.getExpected());
        result.setRunTime(records.stream().map(JudgeRecord::getTimeMs).filter(Objects::nonNull)
                .max(Long::compareTo).orElse(null));
        JudgeRecord failed = records.stream().filter(record -> record.getStatus() != 0).findFirst().orElse(null);
        result.setStatus(failed == null ? 0 : failed.getStatus());
        if (failed != null) {
            result.setErrorMsg(Boolean.TRUE.equals(failed.getHidden())
                    ? "隐藏测试点 #" + failed.getTestcaseNo() + "：" + STATUS_TEXT.get(failed.getStatus())
                    : failed.getErrorMsg());
        }
        return result;
    }

    private static String normalizedOutput(String output) {
        return StringUtils.defaultString(output).trim().replace("\r\n", "\n");
    }

    private record TestCase(String input, String expected, boolean hidden) {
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
            boolean masked = Boolean.TRUE.equals(row.getHidden()) && !"admin".equals(loginUser.getRole());
            vo.setHidden(masked);
            if (masked) {
                vo.setInput(null);
                vo.setExpected(null);
                vo.setActual(null);
                vo.setErrorMsg(null);
            }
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