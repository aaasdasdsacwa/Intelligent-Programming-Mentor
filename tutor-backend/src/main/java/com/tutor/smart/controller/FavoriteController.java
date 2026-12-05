package com.tutor.smart.controller;

import com.tutor.smart.common.BaseResponse;
import com.tutor.smart.common.BusinessException;
import com.tutor.smart.common.ErrorCode;
import com.tutor.smart.common.ResultUtils;
import com.tutor.smart.model.dto.FavoriteRequest;
import com.tutor.smart.model.vo.FavoriteVO;
import com.tutor.smart.service.FavoriteService;
import com.tutor.smart.service.UserService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 收藏控制层接口（阶段7）
 */
@RestController
@RequestMapping("/favorite")
public class FavoriteController {

    @Autowired
    private FavoriteService favoriteService;

    @Autowired
    private UserService userService;

    /**
     * 切换收藏状态，返回切换后的状态（true 已收藏）
     */
    @PostMapping("/toggle")
    public BaseResponse<Boolean> toggle(@RequestBody FavoriteRequest favoriteRequest, HttpServletRequest request) {
        if (favoriteRequest == null) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR);
        }
        Long userId = userService.getLoginUser(request).getId();
        boolean favored = favoriteService.toggle(userId, favoriteRequest.getTargetType(),
                favoriteRequest.getTargetId(), favoriteRequest.getRemark());
        return ResultUtils.success(favored, favored ? "已收藏" : "已取消收藏");
    }

    /**
     * 查询单个目标是否已收藏（做题台进入时回显收藏按钮状态）
     */
    @GetMapping("/status")
    public BaseResponse<Boolean> status(@RequestParam("targetType") String targetType, @RequestParam("targetId") Long targetId,
                                        HttpServletRequest request) {
        Long userId = userService.getLoginUser(request).getId();
        return ResultUtils.success(favoriteService.isFavorite(userId, targetType, targetId));
    }

    /**
     * 收藏列表，targetType 为空返回全部
     */
    @GetMapping("/list")
    public BaseResponse<List<FavoriteVO>> list(@RequestParam(value = "targetType", required = false) String targetType,
                                               HttpServletRequest request) {
        Long userId = userService.getLoginUser(request).getId();
        return ResultUtils.success(favoriteService.list(userId, targetType));
    }

    /**
     * 取消收藏
     */
    @DeleteMapping("/{id}")
    public BaseResponse<Boolean> remove(@PathVariable Long id, HttpServletRequest request) {
        Long userId = userService.getLoginUser(request).getId();
        return ResultUtils.success(favoriteService.remove(userId, id), "已取消收藏");
    }
}
