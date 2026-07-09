package com.fiee.blog.modules.article.mapper;

import com.fiee.blog.modules.article.entity.Category;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.fiee.blog.modules.article.model.vo.PortalCategoryVO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
* @author FIEE
* @description 针对表【tb_category(文章分类表)】的数据库操作Mapper
* @createDate 2026-06-13 17:19:07
* @Entity com.fiee.blog.modules.article.entity.Category
*/
@Mapper
public interface CategoryMapper extends BaseMapper<Category> {
    /**
     * 🎯 高性能级联查询：获取分类列表及每个分类下已发布（status = 1）的博文数量
     * 💡 说明：SQL 实现已移至 resources/mapper/CategoryMapper.xml
     */
    List<PortalCategoryVO> selectPortalCategoryList();

}




