package com.tutor.smart.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.tutor.smart.common.BusinessException;
import com.tutor.smart.common.ErrorCode;
import com.tutor.smart.mapper.LearningPathMapper;
import com.tutor.smart.mapper.PathNodeMapper;
import com.tutor.smart.mapper.ProblemKnowledgeMapper;
import com.tutor.smart.mapper.QuestionSubmitMapper; // 💡 引入我们新写的持久层 Mapper
import com.tutor.smart.model.dto.SubmitQueryRequest; // 💡 引入分页 DTO
import com.tutor.smart.model.dto.SubmitRequest;
import com.tutor.smart.model.entity.LearningPath;
import com.tutor.smart.model.entity.PathNode;
import com.tutor.smart.model.entity.Problem;
import com.tutor.smart.model.entity.ProblemKnowledge;
import com.tutor.smart.model.entity.QuestionSubmit; // 💡 引入提交历史实体
import com.tutor.smart.model.vo.SubmitVO;
import com.tutor.smart.model.vo.UserVO;
import com.tutor.smart.sandbox.CodeSandbox;
import com.tutor.smart.sandbox.model.ExecuteCodeRequest;
import com.tutor.smart.sandbox.model.ExecuteCodeResponse;
import com.tutor.smart.service.JudgeService;
import com.tutor.smart.service.LearningRecordService;
import com.tutor.smart.service.MasteryService;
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
    private QuestionSubmitMapper questionSubmitMapper;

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

        // 2. 构造请求，调用安全代码沙箱进行执行
        ExecuteCodeRequest sandboxRequest = ExecuteCodeRequest.builder()
                .code(submitRequest.getCode())
                .inputCase(problem.getInputCase())
                .language(submitRequest.getLanguage())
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

            // 健壮性比对：清除首尾空格，并将 Windows 换行符 \r\n 统一替换为 Linux 的 \n
            String actualClean = actualOutput.trim().replace("\r\n", "\n");
            String expectedClean = expectedOutput.trim().replace("\r\n", "\n");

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
        QuestionSubmit questionSubmit = new QuestionSubmit();
        questionSubmit.setUserId(loginUser.getId());
        questionSubmit.setProblemId(submitRequest.getProblemId());
        questionSubmit.setLanguage(submitRequest.getLanguage());
        questionSubmit.setCode(submitRequest.getCode());
        questionSubmit.setStatus(submitVO.getStatus()); // 对应 AC、WA、CE、RE 等状态
        questionSubmit.setErrorMsg(submitVO.getErrorMsg());
        questionSubmit.setRunTime(submitVO.getRunTime());

        questionSubmitMapper.insert(questionSubmit); // 数据库新增提交历史记录 [2]
        log.info("💾 数据落盘：成功将本次提交记录持久化至数据库，提交 ID: {}", questionSubmit.getId());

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

        return submitVO;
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

        Page<QuestionSubmit> submitPage = new Page<>(current, pageSize);
        QueryWrapper<QuestionSubmit> queryWrapper = new QueryWrapper<>();

        // 2. 权限判定：学生仅能查看自己的做题历史；管理员有权限查看所有人提交的历史 [2]
        if (!"admin".equals(loginUser.getRole())) {
            queryWrapper.eq("user_id", loginUser.getId());
        }
        if (queryRequest.getProblemId() != null) {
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
        Page<QuestionSubmit> resultPage = questionSubmitMapper.selectPage(submitPage, queryWrapper);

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
                        .orderByAsc("sequence");
                targetNode = pathNodeMapper.selectOne(pointQuery);
            }

            // 2b. 回退：原 tags ↔ matched_tag 匹配
            if (targetNode == null && StringUtils.isNotBlank(problemTags)) {
                String[] tags = problemTags.split(",");
                for (String tag : tags) {
                    QueryWrapper<PathNode> tagQuery = new QueryWrapper<>();
                    tagQuery.eq("path_id", path.getId())
                            .eq("matched_tag", tag.trim())
                            .ne("status", 2);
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