package com.fiee.blog.modules.article.controller;

import com.fiee.blog.common.constant.CommonConstants;
import com.fiee.blog.common.result.Result;
import com.fiee.blog.modules.article.model.vo.PortalTagVO;
import com.fiee.blog.utils.RedisUtils;
import com.fiee.blog.modules.article.service.TagService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * 前台门户：标签云只读控制器
 * 🔓 免鉴权，配备高吞吐 Redis 深度缓存
 */
@Tag(name = "前台门户-公开标签接口", description = "用于前台首页侧边栏极速渲染热门标签云")
@RestController
@RequestMapping("/api/v1/public/tag")
public class PortalTagController {

    @Resource
    private TagService tagService;

    @Resource
    private RedisUtils redisUtils;

    @Operation(summary = "获取全量标签名称集合", description = "配备 Redis 缓存，过期时间 12 小时")
    @GetMapping("/list")
    public Result<List<PortalTagVO>> getPortalTagList() {
        // 1. 尝试从 Redis 读取
        List<PortalTagVO> cachedTags = redisUtils.get(CommonConstants.Redis.TAG_LIST_KEY);
        if (cachedTags != null) {
            return Result.success(cachedTags);
        }

        // 2. 缓存击穿，从数据库读取
        List<PortalTagVO> dbTags = tagService.getPortalTagList();
        redisUtils.set(CommonConstants.Redis.TAG_LIST_KEY, dbTags, 12, TimeUnit.HOURS);

        return Result.success(dbTags);
    }
}
