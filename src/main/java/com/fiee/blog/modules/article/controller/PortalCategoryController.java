package com.fiee.blog.modules.article.controller;

import com.fiee.blog.common.constant.CommonConstants;
import com.fiee.blog.common.result.Result;
import com.fiee.blog.utils.RedisUtils;
import com.fiee.blog.modules.article.model.vo.PortalCategoryVO;
import com.fiee.blog.modules.article.service.CategoryService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * 前台门户：分类只读控制器
 * 🔓 免鉴权，配备高吞吐 Redis 深度缓存
 */
@Tag(name = "前台门户-公开分类接口", description = "提供前台文章分类列表及已发布博文统计数")
@RestController
@RequestMapping("/api/v1/public/category")
public class PortalCategoryController {

    @Resource
    private CategoryService categoryService;

    @Resource
    private RedisUtils redisUtils;


    @Operation(summary = "获取前台全量分类统计列表", description = "配备高吞吐 Redis 深度缓存，1小时有效期，应对百万级首页并发冲击")
    @GetMapping("/list")
    public Result<List<PortalCategoryVO>> getPortalCategoryList() {
        // 1. 尝试从 Redis 极速读入缓存
        List<PortalCategoryVO> cachedList = redisUtils.get(CommonConstants.Redis.CATEGORY_LIST_KEY);
        if (cachedList != null) {
            return Result.success(cachedList);
        }
        //TODO 新增未删除缓存
        // 2. 缓存击穿，从 MySQL 聚合拉取并回写缓存，过期时间设为 12 小时（随文章发布/修改时清理该 Key 即可）
        List<PortalCategoryVO> dbList = categoryService.getPortalCategoryList();
        redisUtils.set(CommonConstants.Redis.CATEGORY_LIST_KEY, dbList, 12, TimeUnit.HOURS);

        return Result.success(dbList);
    }
}