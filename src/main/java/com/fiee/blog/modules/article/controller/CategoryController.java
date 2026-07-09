package com.fiee.blog.modules.article.controller;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.fiee.blog.common.annotation.AccessLimit;
import com.fiee.blog.common.annotation.Log;
import com.fiee.blog.common.result.Result;
import com.fiee.blog.modules.article.entity.Category;
import com.fiee.blog.modules.article.model.vo.CategoryVO;
import com.fiee.blog.modules.article.param.CategoryQueryParam;
import com.fiee.blog.modules.article.service.CategoryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/category")
public class CategoryController {

    @Autowired
    private CategoryService categoryService;


    @Operation(summary = "获取全部分类列表", description = "提供系统全量分类数据，主要用于文章发布与编辑页面的下拉菜单选择")
    @GetMapping("/list")
    public Result<List<CategoryVO>> getCategoryList() {
        // 完美对应前端剥离 Result 结构后的数据流，返回 List<CategoryVO> 列表
        return Result.success(categoryService.getCategoryList());
    }

    @Log("分页检索文章分类")
    @Operation(summary = "分页查询分类列表", description = "支持根据分类名称模糊搜索，用于后台管理页面渲染")
    @GetMapping("/page")
    public Result<IPage<Category>> getCategoryPage(
            @Parameter(description = "查询参数对象(含页码及筛选条件)") CategoryQueryParam queryParam) {
        // 🎯 优化：参数接收完全契合 User/Tag 分页体系
        return Result.success(categoryService.getCategoryPage(queryParam));
    }

    @AccessLimit(seconds = 60, maxCount = 3)
    @Log("保存或修改分类")
    @Operation(summary = "新增或更新文章分类", description = "若传入 ID 执行更新操作，否则执行新增，内置重名校验")
    @PostMapping("/save")
    public Result<Void> saveOrUpdateCategory(@Validated @RequestBody Category category) {
        // 🎯 优化：重名与时间戳控制下沉至 Service
        categoryService.saveOrUpdateCategory(category);
        return Result.success();
    }

    @AccessLimit(seconds = 60, maxCount = 3)
    @Log("删除文章分类")
    @Operation(summary = "根据 ID 删除分类", description = "高危物理删除，会切断与已有文章的映射状态")
    @DeleteMapping("/{id}")
    public Result<Void> deleteCategory(@PathVariable("id") Long id) {
        // 🎯 优化：在强事务保障下安全级联下线分类
        categoryService.deleteCategory(id);
        return Result.success();
    }
}