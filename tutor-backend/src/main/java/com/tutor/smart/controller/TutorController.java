package com.tutor.smart.controller;

import com.tutor.smart.common.BaseResponse;
import com.tutor.smart.common.BusinessException;
import com.tutor.smart.common.ErrorCode;
import com.tutor.smart.common.ResultUtils;
import com.tutor.smart.model.dto.HintRequest;
import com.tutor.smart.model.dto.TutorChatRequest;
import com.tutor.smart.model.vo.ChatMessageVO;
import com.tutor.smart.model.vo.ChatSessionVO;
import com.tutor.smart.model.vo.HintVO;
import com.tutor.smart.model.vo.TutorContextVO;
import com.tutor.smart.service.AiChatService;
import com.tutor.smart.service.TutorService;
import com.tutor.smart.service.UserService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.Data;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;

/**
 * AI 导师控制层（阶段6：三模式对话、渐进式提示、会话管理）
 */
@RestController
@RequestMapping("/tutor")
public class TutorController {

    @Autowired
    private TutorService tutorService;

    @Autowired
    private AiChatService aiChatService;

    @Autowired
    private UserService userService;

    /**
     * 当前用户学情快照（导师页侧栏）
     */
    @GetMapping("/context")
    public BaseResponse<TutorContextVO> getContext(HttpServletRequest request) {
        Long userId = userService.getLoginUser(request).getId();
        return ResultUtils.success(tutorService.getContext(userId));
    }

    /**
     * 导师流式对话
     *
     * <p>登录态必须在当前请求线程内解析完毕，SseEmitter 的推送发生在大模型回调线程上。
     */
    @PostMapping(value = "/chat/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter chatStream(@RequestBody TutorChatRequest chatRequest, HttpServletRequest request) {
        Long userId = userService.getLoginUser(request).getId();
        return tutorService.chatStream(userId, chatRequest);
    }

    /**
     * 我的导师会话列表（不含渐进式提示会话，那类会话挂在做题台上）
     */
    @GetMapping("/sessions")
    public BaseResponse<List<ChatSessionVO>> listSessions(
            @RequestParam(value = "sessionType", required = false) String sessionType,
            @RequestParam(value = "limit", required = false) Integer limit,
            HttpServletRequest request) {
        Long userId = userService.getLoginUser(request).getId();
        List<ChatSessionVO> sessions = aiChatService.listSessions(userId,
                sessionType == null ? AiChatService.TYPE_TUTOR : sessionType, limit);
        return ResultUtils.success(sessions.stream()
                .filter(session -> !"hint".equals(session.getTutorMode()))
                .toList());
    }

    /**
     * 会话消息回放
     */
    @GetMapping("/session/messages")
    public BaseResponse<List<ChatMessageVO>> listMessages(@RequestParam("sessionId") Long sessionId, HttpServletRequest request) {
        Long userId = userService.getLoginUser(request).getId();
        return ResultUtils.success(aiChatService.listMessages(userId, sessionId));
    }

    /**
     * 删除会话
     */
    @PostMapping("/session/delete")
    public BaseResponse<Boolean> deleteSession(@RequestBody IdRequest idRequest, HttpServletRequest request) {
        if (idRequest == null || idRequest.getId() == null) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR);
        }
        Long userId = userService.getLoginUser(request).getId();
        aiChatService.deleteSession(userId, idRequest.getId());
        return ResultUtils.success(true, "会话已删除");
    }

    /**
     * 索取下一级提示（层级由服务端推进，前端无法跳级）
     */
    @PostMapping("/hint")
    public BaseResponse<HintVO> nextHint(@RequestBody HintRequest hintRequest, HttpServletRequest request) {
        Long userId = userService.getLoginUser(request).getId();
        return ResultUtils.success(tutorService.nextHint(userId, hintRequest));
    }

    /**
     * 某题已发放的提示回放（进入做题台时调用，不消耗层级）
     */
    @GetMapping("/hint/history")
    public BaseResponse<HintVO> getHintHistory(@RequestParam("problemId") Long problemId, HttpServletRequest request) {
        Long userId = userService.getLoginUser(request).getId();
        return ResultUtils.success(tutorService.getHintHistory(userId, problemId));
    }

    /**
     * 重置某题的提示进度
     */
    @PostMapping("/hint/reset")
    public BaseResponse<Boolean> resetHint(@RequestBody IdRequest idRequest, HttpServletRequest request) {
        if (idRequest == null || idRequest.getId() == null) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR);
        }
        Long userId = userService.getLoginUser(request).getId();
        tutorService.resetHint(userId, idRequest.getId());
        return ResultUtils.success(true, "提示进度已重置");
    }

    @Data
    public static class IdRequest {
        private Long id;
    }
}
