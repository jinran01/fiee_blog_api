package com.fiee.blog.modules.article.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.fiee.blog.modules.article.entity.Category;
import com.baomidou.mybatisplus.extension.service.IService;
import com.fiee.blog.modules.article.model.vo.CategoryVO;
import com.fiee.blog.modules.article.model.vo.PortalCategoryVO;
import com.fiee.blog.modules.article.param.CategoryQueryParam;

import java.util.List;

/**
* @author FIEE
* @description 针对表【tb_category(文章分类表)】的数据库操作Service
* @createDate 2026-06-13 17:19:07
*/
public interface CategoryService extends IService<Category> {
    /**********************  后台service  ******************************/
    /**
     * 获取系统全部文章分类列表
     *
     * @return 分页展示层 VO 集合
     */
    List<CategoryVO> getCategoryList();

    /**
     * 🎯 新增：分页及条件过滤检索分类列表
     *
     * @param queryParam 过滤检索参数
     * @return 分页结果封装
     */
    IPage<Category> getCategoryPage(CategoryQueryParam queryParam);

    /**
     * 🎯 新增：安全保存或更新分类信息 (含重名和格式清洗校验)
     *
     * @param category 分类实体对象
     */
    void saveOrUpdateCategory(Category category);

    /**
     * 🎯 新增：安全级联删除分类本体并处理文章状态
     *
     * @param id 分类ID
     */
    void deleteCategory(Long id);



    /**********************  前台台service  ******************************/
    /**
     * 🎯 新增：获取前台门户专属的分类及博文数级联统计列表
     */
    List<PortalCategoryVO> getPortalCategoryList();
}
