package com.tutor.smart.controller;

import com.tutor.smart.common.BaseResponse;
import com.tutor.smart.common.ResultUtils;
import com.tutor.smart.model.vo.NotificationVO;
import com.tutor.smart.service.NotificationService;
import com.tutor.smart.service.UserService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 站内通知控制层接口（阶段7）
 */
@RestController
@RequestMapping("/notification")
public class NotificationController {

    @Autowired
    private NotificationService notificationService;

    @Autowired
    private UserService userService;

    @GetMapping("/list")
    public BaseResponse<List<NotificationVO>> list(@RequestParam(value = "onlyUnread", defaultValue = "false") boolean onlyUnread,
                                                   @RequestParam(value = "limit", defaultValue = "50") int limit,
                                                   HttpServletRequest request) {
        Long userId = userService.getLoginUser(request).getId();
        return ResultUtils.success(notificationService.list(userId, onlyUnread, limit));
    }

    /**
     * 未读数量（菜单角标轮询）
     */
    @GetMapping("/unread/count")
    public BaseResponse<Long> countUnread(HttpServletRequest request) {
        Long userId = userService.getLoginUser(request).getId();
        return ResultUtils.success(notificationService.countUnread(userId));
    }

    @PostMapping("/read/{id}")
    public BaseResponse<Boolean> markRead(@PathVariable Long id, HttpServletRequest request) {
        Long userId = userService.getLoginUser(request).getId();
        return ResultUtils.success(notificationService.markRead(userId, id));
    }

    @PostMapping("/read/all")
    public BaseResponse<Integer> markAllRead(HttpServletRequest request) {
        Long userId = userService.getLoginUser(request).getId();
        return ResultUtils.success(notificationService.markAllRead(userId), "已全部标记为已读");
    }

    @DeleteMapping("/{id}")
    public BaseResponse<Boolean> delete(@PathVariable Long id, HttpServletRequest request) {
        Long userId = userService.getLoginUser(request).getId();
        return ResultUtils.success(notificationService.delete(userId, id), "已删除");
    }
}
