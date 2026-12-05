package com.fiee.blog.modules.article.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.fiee.blog.common.es.ArticleDocument;
import com.fiee.blog.modules.article.entity.Article;
import com.baomidou.mybatisplus.extension.service.IService;
import com.fiee.blog.modules.article.model.dto.ArticleDTO;
import com.fiee.blog.modules.article.model.vo.ArticleDetailVO;
import com.fiee.blog.modules.article.model.vo.ArticleListVO;
import com.fiee.blog.modules.article.param.ArticleQueryParam;

import java.util.List;
import java.util.Map;

/**
* @author FIEE
* @description 针对表【tb_article(文章表)】的数据库操作Service
* @createDate 2026-06-13 17:03:11
*/
public interface ArticleService extends IService<Article> {
    Long publishArticle(ArticleDTO articleDTO);
    /**
     * 多条件分页获取文章列表
     *
     * @param queryParam 过滤检索参数
     * @return 分页 VO 结果集
     */
    IPage<ArticleListVO> getArticlePage(ArticleQueryParam queryParam);

    /**
     * 🎯 新增：根据文章 ID 获取编辑详情属性及正文相对路径
     *
     * @param id 文章ID
     * @return 详情 VO
     */
    ArticleDetailVO getArticleDetail(Long id);

    /**
     * 根据文章 ID 获取详情（可控制是否仅限已发布文章、是否自增阅读量）
     *
     * @param id             文章ID
     * @param publishedOnly  是否仅允许读取已发布文章（前台传 true，后台编辑传 false）
     * @param incrementViews 是否自增阅读量（前台阅读传 true，后台编辑传 false）
     */
    ArticleDetailVO getArticleDetail(Long id, boolean publishedOnly, boolean incrementViews);
    /**
     * 🎯 新增：根据 ID 删除文章本体及级联关联关系
     *
     * @param id 文章ID
     */
    void deleteArticle(Long id);

    /**
     * 批量物理删除文章及关联数据，事务提交后同步清理 ES 索引与 Redis 缓存
     */
    /**
     * 批量移入回收站（软删除，保留关联数据以便恢复）
     */
    void deleteArticlesBatch(List<Long> ids);

    /**
     * 从回收站恢复单篇文章
     */
    void restoreArticle(Long id);

    /**
     * 从回收站批量恢复文章
     */
    void restoreArticlesBatch(List<Long> ids);

    /**
     * 彻底物理删除单篇回收站文章（不可恢复）
     */
    void purgeArticle(Long id);

    /**
     * 彻底物理删除多篇回收站文章（不可恢复）
     */
    void purgeArticlesBatch(List<Long> ids);

    /**
     * 快捷切换文章发布状态（0-草稿, 1-已发布），事务提交后同步 ES 索引与前台缓存
     */
    void updateArticleStatus(Long id, Integer status);

    /**
     * 快捷切换文章置顶状态（0-取消置顶, 1-置顶）
     */
    void updateArticleTop(Long id, Integer isTop);

    /**
     * 点赞/收藏
     * @param articleId
     * @return
     */
    Map<String,Object> toggleLike(Long articleId);
    Map<String,Object> toggleStar(Long articleId);


    /**
     * 定时缓存持久化
     */
    void syncMetricsCacheToDatabase();
    List<ArticleDocument> searchArticles(String keyword);
}
