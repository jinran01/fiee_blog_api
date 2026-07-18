package com.fiee.blog.modules.article.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.fiee.blog.exception.BusinessException;
import com.fiee.blog.modules.article.entity.Article;
import com.fiee.blog.modules.article.entity.Category;
import com.fiee.blog.modules.article.model.vo.CategoryVO;
import com.fiee.blog.modules.article.model.vo.PortalCategoryVO;
import com.fiee.blog.modules.article.param.CategoryQueryParam;
import com.fiee.blog.modules.article.service.ArticleService;
import com.fiee.blog.modules.article.service.CategoryService;
import com.fiee.blog.modules.article.mapper.CategoryMapper;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
* @author FIEE
* @description 针对表【tb_category(文章分类表)】的数据库操作Service实现
* @createDate 2026-06-13 17:19:07
*/
@Service
public class CategoryServiceImpl extends ServiceImpl<CategoryMapper, Category> implements CategoryService {
    @Autowired
    private ArticleService articleService;

    @Override
    public List<CategoryVO> getCategoryList() {
        // 1. 查询所有分类数据（按创建时间降序排序）
        LambdaQueryWrapper<Category> wrapper = new LambdaQueryWrapper<>();
        wrapper.orderByDesc(Category::getCreateTime);
        List<Category> categoryList = this.list(wrapper);

        // 2. 将 Entity 转换为 VO 对象，过滤多余的数据库审计字段（如创建、更新时间等）
        List<CategoryVO> voList = new ArrayList<>();
        for (Category category : categoryList) {
            CategoryVO vo = new CategoryVO();
            BeanUtils.copyProperties(category, vo);
            voList.add(vo);
        }
        return voList;
    }

    /**
     * 🎯 实现：条件检索与分页拼接 (完美配合基础 BasePageParam 引擎)
     */
    @Override
    public IPage<Category> getCategoryPage(CategoryQueryParam queryParam) {
        // 1. 利用 BasePageParam 内置的方法构建分页参数
        Page<Category> page = queryParam.buildPage();

        // 2. 组装查询 wrapper
        LambdaQueryWrapper<Category> wrapper = new LambdaQueryWrapper<>();
        if (queryParam.getCategoryName() != null && !queryParam.getCategoryName().trim().isEmpty()) {
            wrapper.like(Category::getCategoryName, queryParam.getCategoryName().trim());
        }
        wrapper.orderByDesc(Category::getCreateTime);

        // 3. 执行 MyBatis-Plus 物理分页
        return this.page(page, wrapper);
    }

    /**
     * 🎯 实现：保存和修改合并落库 (含清洗和高强度排重)
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void saveOrUpdateCategory(Category category) {
        if (category.getCategoryName() == null || category.getCategoryName().trim().isEmpty()) {
            throw new BusinessException("操作受阻：分类名称不能为空");
        }

        // 自动清洗首尾多余空格
        String trimmedName = category.getCategoryName().trim();
        category.setCategoryName(trimmedName);

        // 防重名验证，防止底层 UK_ 索引导致事务崩溃
        LambdaQueryWrapper<Category> wrapper = new LambdaQueryWrapper<Category>()
                .eq(Category::getCategoryName, trimmedName);
        if (category.getId() != null) {
            wrapper.ne(Category::getId, category.getId()); // 修改时排除自己本身
        }
        if (this.count(wrapper) > 0) {
            throw new BusinessException("该分类名称 \"" + trimmedName + "\" 已经存在，请换个名字");
        }

        // 填充创建与更新时间
        if (category.getId() == null) {
            category.setCreateTime(LocalDateTime.now());
        }
        category.setUpdateTime(LocalDateTime.now());

        this.saveOrUpdate(category);
    }

    /**
     * 🎯 实现：强事务安全删除分类
     * 已加入数据关联性校验，阻止删除包含发布中文章的分类
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteCategory(Long id) {
        // 1. 验证目标项存在性
        Category category = this.getById(id);
        if (category == null) {
            throw new BusinessException("删除失败：目标分类已被移去或不存在");
        }

        // 2. 🎯 安全拦截：检查该分类下是否依然绑定有发布中的文章
        Long count = articleService.count(
                new LambdaQueryWrapper<Article>()
                        .eq(Article::getCategoryId, id)
                        .eq(Article::getStatus, 1) // 1 代表已发布状态
        );
        if (count > 0) {
            throw new BusinessException("操作受阻：该分类下仍绑定有 " + count + " 篇发布中的文章，请先调整相关文章分类后再进行删除");
        }
        // 3. 物理清除
        this.removeById(id);
    }

    /*********************************************前台***********************************/
    /**
     * 🎯 实现：调用升级后的 Mapper 执行前台级联聚合统计
     */
    @Override
    public List<PortalCategoryVO> getPortalCategoryList() {
        return baseMapper.selectPortalCategoryList();
    }

}



