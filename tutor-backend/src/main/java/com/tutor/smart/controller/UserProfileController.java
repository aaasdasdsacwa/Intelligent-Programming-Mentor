package com.tutor.smart.controller;

import com.tutor.smart.common.BaseResponse;
import com.tutor.smart.common.BusinessException;
import com.tutor.smart.common.ErrorCode;
import com.tutor.smart.common.ResultUtils;
import com.tutor.smart.model.dto.UserProfileSaveRequest;
import com.tutor.smart.model.vo.ProfileCenterVO;
import com.tutor.smart.model.vo.UserProfileVO;
import com.tutor.smart.model.vo.UserVO;
import com.tutor.smart.service.FavoriteService;
import com.tutor.smart.service.NotificationService;
import com.tutor.smart.service.ReportService;
import com.tutor.smart.service.UserProfileService;
import com.tutor.smart.service.UserService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 用户学习画像控制层接口
 */
@RestController
@RequestMapping("/profile")
public class UserProfileController {

    @Autowired
    private UserProfileService userProfileService;

    @Autowired
    private UserService userService;

    @Autowired
    private ReportService reportService;

    @Autowired
    private FavoriteService favoriteService;

    @Autowired
    private NotificationService notificationService;

    /**
     * 保存/更新学习画像
     */
    @PostMapping("/save")
    public BaseResponse<Boolean> save(@RequestBody UserProfileSaveRequest saveRequest, HttpServletRequest request) {
        if (saveRequest == null) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR);
        }
        Long userId = userService.getLoginUser(request).getId();
        boolean result = userProfileService.saveOrUpdateProfile(saveRequest, userId);
        return ResultUtils.success(result, "保存成功");
    }

    /**
     * 查询当前用户学习画像（未填写返回 data=null）
     */
    @GetMapping
    public BaseResponse<UserProfileVO> get(HttpServletRequest request) {
        Long userId = userService.getLoginUser(request).getId();
        UserProfileVO profileVO = userProfileService.getProfileVO(userId);
        return ResultUtils.success(profileVO);
    }

    /**
     * 个人中心聚合数据（阶段7）
     */
    @GetMapping("/center")
    public BaseResponse<ProfileCenterVO> center(HttpServletRequest request) {
        UserVO loginUser = userService.getLoginUser(request);
        Long userId = loginUser.getId();

        ProfileCenterVO centerVO = new ProfileCenterVO();
        centerVO.setUser(loginUser);
        centerVO.setProfile(userProfileService.getProfileVO(userId));
        centerVO.setStats(reportService.getReport(userId).getStats());
        centerVO.setFavoriteCount(favoriteService.count(userId));
        centerVO.setUnreadNotificationCount(notificationService.countUnread(userId));
        return ResultUtils.success(centerVO);
    }
}
