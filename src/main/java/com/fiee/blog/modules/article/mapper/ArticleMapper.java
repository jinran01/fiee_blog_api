package com.fiee.blog.modules.article.mapper;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.fiee.blog.modules.article.entity.Article;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.fiee.blog.modules.article.model.dto.RssArticleDTO;
import com.fiee.blog.modules.article.model.vo.ArticleListVO;
import com.fiee.blog.modules.article.param.ArticleQueryParam;
import com.fiee.blog.modules.system.model.vo.DashboardStatsVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Map;


/**
* @author FIEE
* @description 针对表【tb_article(文章表)】的数据库操作Mapper
* @createDate 2026-06-13 17:03:11
* @Entity com.fiee.blog.modules.article.entity.Article
*/
@Mapper
public interface ArticleMapper extends BaseMapper<Article> {
    /**
     * 多条件关联分页查询文章
     * MyBatis-Plus 分页插件会自动拦截首个 IPage 参数并追加 LIMIT 完成物理分页与总条数统计
     *
     * @param page       分页对象
     * @param queryParam 过滤与条件检索参数
     * @return 关联后的 VO 结果分页集
     */
    IPage<ArticleListVO> selectArticlePage(IPage<ArticleListVO> page, @Param("param") ArticleQueryParam queryParam);

    /**
     * 🎯 新增：根据文章 ID 连表查询该文章绑定的所有标签名称
     *
     * @param articleId 文章ID
     * @return 标签名称集合
     */
    List<String> selectTagNamesByArticleId(@Param("articleId") Long articleId);
    /**
     * 🎯 新增：根据文章 ID 级联清除 tb_article_tag 中间关联表数据
     *
     * @param articleId 文章ID
     */
    void deleteArticleTagsByArticleId(@Param("articleId") Long articleId);

    /**
     * 加载最新的 5 篇关联文章
     */
    List<DashboardStatsVO.RecentArticleVO> selectRecentArticles();
    /**
     * 连表聚合查询分类占比数据
     */
    List<DashboardStatsVO.StatItemVO> selectCategoryStats();
    /**
     * 查询七天的文章发布趋势
     */
    List<Map<String, Object>> selectPublishTrend();
    /**
     * 查询七天的网站访问量
     */
    List<Map<String, Object>> selectViewTrend();

    /**
     * 查询Rss文章
     */
    List<RssArticleDTO> selectLatestRssArticles(@Param("limit") int limit);

    /**
     * 绕过逻辑删除，查询回收站中的文章（is_deleted = 1）
     */
    List<Article> selectRecycledByIds(@Param("ids") List<Long> ids);

    /**
     * 将回收站中的文章恢复为正常状态（is_deleted: 1 -> 0）
     */
    int restoreByIds(@Param("ids") List<Long> ids);

    /**
     * 彻底物理删除回收站中的文章（仅限 is_deleted = 1）
     */
    int physicalDeleteByIds(@Param("ids") List<Long> ids);
}




