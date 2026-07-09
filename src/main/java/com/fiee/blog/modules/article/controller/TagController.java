package com.fiee.blog.modules.article.controller;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.fiee.blog.common.annotation.AccessLimit;
import com.fiee.blog.common.annotation.Log;
import com.fiee.blog.common.result.Result;
import com.fiee.blog.modules.article.entity.Tag;
import com.fiee.blog.modules.article.param.TagQueryParam;
import com.fiee.blog.modules.article.service.TagService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import jakarta.annotation.Resource;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/v1/tag")
public class TagController {

    @Resource
    private TagService tagService;

    @Operation(summary = "获取全量标签名称列表", description = "用于发布文章页面下拉框的数据反显")
    @GetMapping("/list")
    public Result<List<String>> getTagList() {
        // 查询 tb_tag 中的全部数据
        List<Tag> list = tagService.list();
        // 提取所有的标签名称返回给前端
        List<String> tagNames = list.stream()
                .map(Tag::getTagName)
                .collect(Collectors.toList());
        return Result.success(tagNames);
    }

    @Log("分页检索标签")
    @Operation(summary = "分页查询标签列表", description = "支持模糊匹配过滤检索，提供后台标签管理模块使用")
    @GetMapping("/page")
    public Result<IPage<Tag>> getTagPage(
            @Parameter(description = "查询参数对象(含页码及筛选条件)") TagQueryParam queryParam) {
        // 🎯 优化：接收统一的 TagQueryParam 传参对象，内部调用 Service 实现
        return Result.success(tagService.getTagPage(queryParam));
    }

    @AccessLimit(seconds = 60, maxCount = 3)
    @Log("保存或修改标签")
    @Operation(summary = "保存或更新标签实体", description = "新增或修改标签对象")
    @PostMapping("/save")
    public Result<Void> saveOrUpdateTag(@Validated @RequestBody Tag tag) {
        tagService.saveOrUpdate(tag);
        return Result.success();
    }

    @AccessLimit(seconds = 60, maxCount = 3)
    @Log("物理删除标签")
    @Operation(summary = "根据 ID 删除特定标签", description = "注意：删除标签会将对应中间关联表的绑定关系彻底切断")
    @DeleteMapping("/{id}")
    public Result<Void> deleteTag(@PathVariable("id") Long id) {
        tagService.deleteTag(id);
        return Result.success();
    }
}