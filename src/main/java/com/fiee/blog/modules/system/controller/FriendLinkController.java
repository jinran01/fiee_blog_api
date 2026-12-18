package com.fiee.blog.modules.system.controller;


import com.baomidou.mybatisplus.core.metadata.IPage;
import com.fiee.blog.common.annotation.AccessLimit;
import com.fiee.blog.common.annotation.Log;
import com.fiee.blog.common.result.Result;
import com.fiee.blog.modules.system.entity.FriendLink;
import com.fiee.blog.modules.system.model.vo.PortalFriendLinkVO;
import com.fiee.blog.modules.system.param.LinkQueryParam;
import com.fiee.blog.modules.system.service.FriendLinkService;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1")
public class FriendLinkController {

    @Autowired
    private FriendLinkService friendLinkService;

    /* ==================== 🌐 前台博客接口 (无需登录) ==================== */

    /**
     * 查询所有审核通过的友链列表（展示在前台）
     */
    @Operation(summary = "前台获取友链列表")
    @GetMapping("/public/links/list")
    public Result<List<PortalFriendLinkVO>> getActiveLinks() {
        List<PortalFriendLinkVO> list = friendLinkService.listActiveLinks();
        return Result.success(list);
    }

    /**
     * 前台用户自主申请友链（默认进入待审核状态）
     */
    @Log("友链申请")
    @AccessLimit(seconds = 60, maxCount = 1)
    @Operation(summary = "前台友链申请")
    @PostMapping("/public/links/apply")
    public Result<Boolean> applyLink(@RequestBody FriendLink friendLink) {
        boolean saved = friendLinkService.applyLink(friendLink);
        return Result.success(saved);
    }

    /* ==================== ⚙️ 后台管理接口 (需鉴权/管理员角色) ==================== */

    /**
     * 后台分页/条件查询所有友链（包含待审核、拒绝的）
     */
    @Operation(summary = "后台友链列表")
    @GetMapping("/links/page")
    public Result<IPage<FriendLink>> getLinkPage(LinkQueryParam linkQueryParam) {
        // 业务层根据状态和关键词筛选
        return Result.success(friendLinkService.getLinkPage(linkQueryParam));
    }

    /**
     * 管理员审核或修改友链信息
     */
    @Log("修改友链信息")
    @AccessLimit(seconds = 60, maxCount = 10)
    @Operation(summary = "后台修改友链信息")
    @PutMapping("/links/update")
    public Result<Boolean> updateLink(@RequestBody FriendLink friendLink) {
        boolean updated = friendLinkService.updateLinkAndNotify(friendLink);
        return Result.success(updated);
    }

    /**
     * 删除友链
     */
    @AccessLimit(seconds = 60, maxCount = 50)
    @Log(value = "后台删除友链")
    @Operation(summary = "后台删除友链")
    @DeleteMapping("/links/delete/{id}")
    public Result<Boolean> deleteLink(@PathVariable Long id) {
        boolean removed = friendLinkService.removeById(id);
        return Result.success(removed);
    }
}