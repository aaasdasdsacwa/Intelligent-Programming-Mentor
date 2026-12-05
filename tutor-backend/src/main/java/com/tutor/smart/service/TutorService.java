package com.tutor.smart.service;

import com.tutor.smart.model.dto.HintRequest;
import com.tutor.smart.model.dto.TutorChatRequest;
import com.tutor.smart.model.vo.HintVO;
import com.tutor.smart.model.vo.TutorContextVO;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * AI 导师服务（阶段6）
 *
 * <p>与通用问答的区别：导师带学情（画像 + 掌握度 + 错题），并按 guide/explain/challenge
 * 三种模式切换教学策略；引导模式下不直接给答案。
 */
public interface TutorService {

    /** 引导模式：苏格拉底式追问，只点方向不给答案 */
    String MODE_GUIDE = "guide";

    /** 讲解模式：系统讲清概念与示例 */
    String MODE_EXPLAIN = "explain";

    /** 挑战模式：出题考学生并点评 */
    String MODE_CHALLENGE = "challenge";

    /** 渐进式提示最高层级 */
    int MAX_HINT_LEVEL = 3;

    /**
     * 当前用户学情快照（导师页侧栏 + Prompt 注入共用）
     */
    TutorContextVO getContext(Long userId);

    /**
     * 导师流式对话，token 逐字推送；生成完毕后整段落库到 ai_chat_message
     */
    SseEmitter chatStream(Long userId, TutorChatRequest chatRequest);

    /**
     * 渐进式提示：层级由服务端按该题已发放条数推进，到顶后不再加码
     */
    HintVO nextHint(Long userId, HintRequest hintRequest);

    /**
     * 查询某题已发放的提示（做题台进入时回放，不消耗层级）
     */
    HintVO getHintHistory(Long userId, Long problemId);

    /**
     * 重置某题的提示进度（重新做题时用）
     */
    void resetHint(Long userId, Long problemId);
}
