package com.tutor.smart.controller;

import com.tutor.smart.common.BaseResponse;
import com.tutor.smart.common.BusinessException;
import com.tutor.smart.common.ErrorCode;
import com.tutor.smart.common.ResultUtils;
import com.tutor.smart.model.dto.UserProfileSaveRequest;
import com.tutor.smart.model.vo.UserProfileVO;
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
}
