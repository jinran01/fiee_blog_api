package com.fiee.blog.modules.article.service.impl;

import cn.dev33.satoken.exception.NotLoginException;
import cn.dev33.satoken.stp.StpUtil;
import co.elastic.clients.elasticsearch._types.query_dsl.Query;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.fiee.blog.common.constant.CommonConstants;
import com.fiee.blog.common.es.ArticleDocument;
import com.fiee.blog.exception.BusinessException;
import com.fiee.blog.modules.article.entity.Article;
import com.fiee.blog.modules.article.entity.ArticleLike;
import com.fiee.blog.modules.article.entity.ArticleStar;
import com.fiee.blog.modules.article.entity.ArticleTag;
import com.fiee.blog.modules.article.entity.Category;
import com.fiee.blog.modules.article.entity.Tag;
import com.fiee.blog.modules.article.mapper.ArticleLikeMapper;
import com.fiee.blog.modules.article.mapper.ArticleMapper;
import com.fiee.blog.modules.article.mapper.ArticleStarMapper;
import com.fiee.blog.modules.article.mapper.CategoryMapper;
import com.fiee.blog.modules.article.model.dto.AdjacentArticleDTO;
import com.fiee.blog.modules.article.model.dto.ArticleDTO;
import com.fiee.blog.modules.article.model.dto.ArticleSyncSearchDTO;
import com.fiee.blog.modules.article.model.vo.ArticleDetailVO;
import com.fiee.blog.modules.article.model.vo.ArticleListVO;
import com.fiee.blog.modules.article.param.ArticleQueryParam;
import com.fiee.blog.modules.article.service.ArticleService;
import com.fiee.blog.modules.article.service.ArticleTagService;
import com.fiee.blog.modules.article.service.TagService;
import com.fiee.blog.modules.system.entity.User;
import com.fiee.blog.modules.system.service.UserService;
import com.fiee.blog.utils.TransactionAfterCommitUtils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.elasticsearch.client.elc.NativeQuery;
import org.springframework.data.elasticsearch.core.ElasticsearchOperations;
import org.springframework.data.elasticsearch.core.SearchHits;
import org.springframework.data.elasticsearch.core.query.HighlightQuery;
import org.springframework.data.elasticsearch.core.query.highlight.Highlight;
import org.springframework.data.elasticsearch.core.query.highlight.HighlightField;
import org.springframework.data.elasticsearch.core.query.highlight.HighlightParameters;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

import static com.fiee.blog.common.constant.CommonConstants.Redis.*;
import static com.fiee.blog.config.RabbitMqConfig.ARTICLE_SEARCH_EXCHANGE;
import static com.fiee.blog.config.RabbitMqConfig.ARTICLE_SEARCH_ROUTING_KEY;

/**
 * @author FIEE
 * @description 针对表【tb_article(文章表)】的数据库操作Service实现
 */
@Slf4j
@Service
public class ArticleServiceImpl extends ServiceImpl<ArticleMapper, Article>
        implements ArticleService {

    @Autowired
    private UserService userService;
    @Autowired
    private TagService tagService;
    @Autowired
    private ArticleTagService articleTagService;
    @Autowired
    private com.fiee.blog.utils.RedisUtils redisUtils;
    @Autowired
    private CategoryMapper categoryMapper;
    @Autowired
    private ArticleLikeMapper articleLikeMapper;
    @Autowired
    private ArticleStarMapper articleStarMapper;
    @Autowired
    private RabbitTemplate rabbitTemplate;
    @Autowired
    private ElasticsearchOperations elasticsearchOperations;

    /**
     * 保存或发布文章的核心实现
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long publishArticle(ArticleDTO dto) {
        Article article = new Article();
        BeanUtils.copyProperties(dto, article);
        article.setIsTop(dto.getIstop());

        Long currentUserId = StpUtil.getLoginIdAsLong();
        boolean isUpdate = dto.getId() != null;

        if (!isUpdate) {
            // ================= 新增文章分支 =================
            article.setCreator(currentUserId);
            article.setIsTop(dto.getIstop() == null ? 0 : dto.getIstop());
            article.setCreateTime(LocalDateTime.now());
            article.setUpdateTime(LocalDateTime.now());
            this.save(article);
        } else {
            // ================= 更新文章分支 =================
            Article oldArticle = this.getById(dto.getId());
            if (oldArticle == null || Objects.equals(oldArticle.getIsDeleted(), 1)) {
                throw new BusinessException(404, "目标文章不存在或已在回收站中，请先恢复后再编辑");
            }
            if (!Objects.equals(oldArticle.getCreator(), currentUserId) && !StpUtil.hasRole("admin")) {
                throw new BusinessException(403, "安全验证未通过：您无权修改他人的作品");
            }
            article.setCreator(oldArticle.getCreator());
            article.setIsTop(dto.getIstop() == null ? oldArticle.getIsTop() : dto.getIstop());
            article.setUpdateTime(LocalDateTime.now());
            this.updateById(article);

            // 清理原有的文章-标签关联关系，用于后续重新绑定
            articleTagService.remove(new LambdaQueryWrapper<ArticleTag>().eq(ArticleTag::getArticleId, article.getId()));
        }

        // 2. 处理多对多标签绑定逻辑
        if (dto.getTags() != null && !dto.getTags().isEmpty()) {
            this.bindArticleTags(article.getId(), dto.getTags());
        }

        final Long articleId = article.getId();
        // 3. 事务提交后再失效前台分类/标签缓存，并同步 Elasticsearch 索引状态
        if (article.getStatus() != null && article.getStatus() == CommonConstants.Status.ARTICLE_PUBLISHED) {
            try {
                String authorName = "匿名作者";
                User user = userService.getById(article.getCreator());
                if (user != null) {
                    authorName = user.getUsername();
                }

                ArticleSyncSearchDTO syncMsg = new ArticleSyncSearchDTO();
                syncMsg.setId(articleId);
                syncMsg.setTitle(article.getTitle());
                syncMsg.setSummary(article.getSummary());
                syncMsg.setAuthorName(authorName);
                syncMsg.setOssPath(article.getContent());

                TransactionAfterCommitUtils.runAfterCommit(() -> {
                    redisUtils.delete(TAG_LIST_KEY);
                    redisUtils.delete(CATEGORY_LIST_KEY);
                    try {
                        rabbitTemplate.convertAndSend(
                                ARTICLE_SEARCH_EXCHANGE,
                                ARTICLE_SEARCH_ROUTING_KEY,
                                syncMsg
                        );
                    } catch (Exception mqErr) {
                        log.error("❌ [文章服务] 事务提交后投递 ES 同步消息失败，文章ID: {}", articleId, mqErr);
                    }
                });
            } catch (Exception e) {
                log.error("❌ [文章服务] 组装文章同步消息失败，文章ID: {}", articleId, e);
            }
        } else {
            // 文章被保存/降级为草稿：事务提交后同步清理缓存，若是更新旧文章则从 ES 中移除旧索引
            TransactionAfterCommitUtils.runAfterCommit(() -> {
                redisUtils.delete(TAG_LIST_KEY);
                redisUtils.delete(CATEGORY_LIST_KEY);
                if (isUpdate) {
                    deleteEsDocumentSafely(articleId);
                }
            });
        }

        return articleId;
    }

    @Override
    public IPage<ArticleListVO> getArticlePage(ArticleQueryParam queryParam) {
        Page<ArticleListVO> page = queryParam.buildPage();
        return baseMapper.selectArticlePage(page, queryParam);
    }

    @Override
    public ArticleDetailVO getArticleDetail(Long articleId) {
        return getArticleDetail(articleId, false, true);
    }

    /**
     * 🎯 根据文章 ID 组装详情数据
     * 1. 先校验文章存在性与发布态，再决定是否自增阅读量（防止前台草稿探测刷阅读量）；
     * 2. 点赞/收藏数以 MySQL 持久层为准，用户是否已点赞/已收藏支持 Redis 缓存 + DB 兜底回源；
     * 3. 作者与分类查询均做空值防护，避免关联数据被删后触发 NPE。
     */
    @Override
    public ArticleDetailVO getArticleDetail(Long articleId, boolean publishedOnly, boolean incrementViews) {
        // 1. 查询文章基础实体并优先做状态拦截（回收站文章不可直接阅读/编辑）
        Article article = this.getById(articleId);
        if (article == null || Objects.equals(article.getIsDeleted(), 1)) {
            throw new BusinessException(404, "目标文章不存在或已被移入回收站");
        }
        if (publishedOnly && !Objects.equals(article.getStatus(), CommonConstants.Status.ARTICLE_PUBLISHED)) {
            throw new BusinessException(404, "访问被拒绝：文章尚未发布或已被作者下架");
        }

        // 2. 阅读量处理：仅前台阅读时自增并标记脏集合；后台编辑只读取当前值
        String viewKey = KEY_VIEWS + articleId;
        long baseViews = article.getViews() != null ? article.getViews() : 0L;
        Long currentViews;
        if (incrementViews) {
            redisUtils.setIfAbsent(viewKey, baseViews);
            currentViews = redisUtils.incr(viewKey, 1L);
            redisUtils.sAdd(ARTICLE_METRICS_DIRTY_KEY, String.valueOf(articleId));
        } else {
            Object rawViews = redisUtils.get(viewKey);
            currentViews = (rawViews instanceof Number num) ? num.longValue() : baseViews;
        }

        // 3. 拷贝基础属性并安全补全作者与分类信息
        ArticleDetailVO detailVO = new ArticleDetailVO();
        BeanUtils.copyProperties(article, detailVO);
        detailVO.setIstop(article.getIsTop());

        User author = article.getCreator() != null ? userService.getById(article.getCreator()) : null;
        if (author != null) {
            detailVO.setNickname(author.getNickname());
            detailVO.setAvatar(author.getAvatar());
        }
        Category category = article.getCategoryId() != null ? categoryMapper.selectById(article.getCategoryId()) : null;
        if (category != null) {
            detailVO.setCategoryName(category.getCategoryName());
        }

        detailVO.setViews(currentViews != null ? currentViews : baseViews);
        // 点赞数与收藏数已落表同步更新，直接以 MySQL 持久化数值为准，彻底杜绝 Redis 清空导致归零
        detailVO.setLikes(article.getLikes() != null ? article.getLikes() : 0L);
        detailVO.setStars(article.getStars() != null ? article.getStars() : 0L);

        // 4. 连表查询关联标签列表
        List<String> tags = baseMapper.selectTagNamesByArticleId(articleId);
        detailVO.setTags(tags != null ? tags : new ArrayList<>());

        // 5. 反显当前登录用户的点赞/收藏高亮状态（优先 Redis，未命中则回源 MySQL 关系表）
        if (StpUtil.isLogin()) {
            Long loginUserId = StpUtil.getLoginIdAsLong();
            detailVO.setIsLiked(hasUserLikedArticle(articleId, loginUserId));
            detailVO.setIsStarred(hasUserStarredArticle(articleId, loginUserId));
        }

        // 6. 上一篇 / 下一篇已发布且未删除的文章
        Map<String, AdjacentArticleDTO> adjacentMap = new HashMap<>();
        Article prev = this.getOne(new LambdaQueryWrapper<Article>()
                .lt(Article::getId, articleId)
                .eq(Article::getStatus, CommonConstants.Status.ARTICLE_PUBLISHED)
                .eq(Article::getIsDeleted, 0)
                .orderByDesc(Article::getId)
                .last("LIMIT 1"));

        Article next = this.getOne(new LambdaQueryWrapper<Article>()
                .gt(Article::getId, articleId)
                .eq(Article::getStatus, CommonConstants.Status.ARTICLE_PUBLISHED)
                .eq(Article::getIsDeleted, 0)
                .orderByAsc(Article::getId)
                .last("LIMIT 1"));

        adjacentMap.put("prev", prev != null ? new AdjacentArticleDTO(prev.getId(), prev.getTitle()) : null);
        adjacentMap.put("next", next != null ? new AdjacentArticleDTO(next.getId(), next.getTitle()) : null);
        detailVO.setAdjacentArticle(adjacentMap);

        return detailVO;
    }

    /**
     * 👍 点赞 / 取消点赞（MySQL tb_article_like 关系表持久化 + Redis Set 缓存同步）
     * 通过联合唯一索引 uk_user_article(user_id, article_id) 保证并发幂等，且历史点赞数不会因 Redis 重启清零。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> toggleLike(Long articleId) {
        if (!StpUtil.isLogin()) {
            throw new NotLoginException("未登录", null, null);
        }
        Article article = this.getById(articleId);
        if (article == null || Objects.equals(article.getIsDeleted(), 1)) {
            throw new BusinessException(404, "目标文章不存在或已被移入回收站");
        }

        Long userId = StpUtil.getLoginIdAsLong();
        String userStr = String.valueOf(userId);
        String redisKey = KEY_USER_LIKE + articleId;

        // 1. 先尝试按 (user_id, article_id) 删除：删到记录说明原本已点赞 -> 本次为取消点赞
        int deleted = articleLikeMapper.delete(new LambdaQueryWrapper<ArticleLike>()
                .eq(ArticleLike::getUserId, userId)
                .eq(ArticleLike::getArticleId, articleId));

        boolean likedAction;
        if (deleted > 0) {
            likedAction = false;
            this.update()
                    .setSql("likes = GREATEST(COALESCE(likes, 0) - 1, 0)")
                    .eq("id", articleId)
                    .update();
        } else {
            // 未点赞 -> 写入关系表（利用唯一索引拦截高并发重复点击）
            ArticleLike likeRecord = new ArticleLike();
            likeRecord.setUserId(userId);
            likeRecord.setArticleId(articleId);
            likeRecord.setCreateTime(LocalDateTime.now());
            try {
                articleLikeMapper.insert(likeRecord);
                this.update()
                        .setSql("likes = COALESCE(likes, 0) + 1")
                        .eq("id", articleId)
                        .update();
            } catch (DuplicateKeyException ignored) {
                // 并发重复点击时已存在记录，保持已点赞态即可，不重复加计数
            }
            likedAction = true;
        }

        // 2. 事务提交后再同步更新 Redis Set（仅在缓存键存在时维护，避免脏缓存）
        final boolean finalLikedAction = likedAction;
        TransactionAfterCommitUtils.runAfterCommit(() -> {
            if (Boolean.TRUE.equals(redisUtils.hasKey(redisKey))) {
                if (finalLikedAction) {
                    redisUtils.sAdd(redisKey, userStr);
                } else {
                    redisUtils.sRemove(redisKey, userStr);
                }
            }
        });

        // 3. 回读最新的持久化点赞总数
        Article latest = this.getById(articleId);
        long finalLikes = (latest != null && latest.getLikes() != null) ? latest.getLikes() : 0L;

        Map<String, Object> result = new HashMap<>();
        result.put("isLiked", likedAction);
        result.put("likes", finalLikes);
        return result;
    }

    /**
     * ⭐ 收藏 / 取消收藏（MySQL tb_article_star 关系表持久化 + Redis Set 缓存同步）
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> toggleStar(Long articleId) {
        if (!StpUtil.isLogin()) {
            throw new NotLoginException("未登录", null, null);
        }
        Article article = this.getById(articleId);
        if (article == null || Objects.equals(article.getIsDeleted(), 1)) {
            throw new BusinessException(404, "目标文章不存在或已被移入回收站");
        }

        Long userId = StpUtil.getLoginIdAsLong();
        String userStr = String.valueOf(userId);
        String redisKey = KEY_USER_STAR + articleId;

        int deleted = articleStarMapper.delete(new LambdaQueryWrapper<ArticleStar>()
                .eq(ArticleStar::getUserId, userId)
                .eq(ArticleStar::getArticleId, articleId));

        boolean starredAction;
        if (deleted > 0) {
            starredAction = false;
            this.update()
                    .setSql("stars = GREATEST(COALESCE(stars, 0) - 1, 0)")
                    .eq("id", articleId)
                    .update();
        } else {
            ArticleStar starRecord = new ArticleStar();
            starRecord.setUserId(userId);
            starRecord.setArticleId(articleId);
            starRecord.setCreateTime(LocalDateTime.now());
            try {
                articleStarMapper.insert(starRecord);
                this.update()
                        .setSql("stars = COALESCE(stars, 0) + 1")
                        .eq("id", articleId)
                        .update();
            } catch (DuplicateKeyException ignored) {
                // 并发重复点击幂等兜底
            }
            starredAction = true;
        }

        final boolean finalStarredAction = starredAction;
        TransactionAfterCommitUtils.runAfterCommit(() -> {
            if (Boolean.TRUE.equals(redisUtils.hasKey(redisKey))) {
                if (finalStarredAction) {
                    redisUtils.sAdd(redisKey, userStr);
                } else {
                    redisUtils.sRemove(redisKey, userStr);
                }
            }
        });

        Article latest = this.getById(articleId);
        long finalStars = (latest != null && latest.getStars() != null) ? latest.getStars() : 0L;

        Map<String, Object> result = new HashMap<>();
        result.put("isStarred", starredAction);
        result.put("stars", finalStars);
        return result;
    }

    /**
     * 🎯 将单篇文章移入回收站（软删除：is_deleted = 1）
     * 保留标签/点赞/收藏关系表以便后续一键恢复；事务提交后下线 ES 搜索索引与前台分类/标签缓存
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteArticle(Long id) {
        deleteArticlesBatch(Collections.singletonList(id));
    }

    /**
     * 批量将文章移入回收站（软删除：is_deleted = 1）
     * 保留标签/点赞/收藏关联表以便恢复；事务提交后同步下线 ES 索引与前台分类/标签缓存
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteArticlesBatch(List<Long> ids) {
        List<Long> distinctIds = sanitizeIds(ids, "请选择要移入回收站的文章");

        List<Article> articles = this.list(new LambdaQueryWrapper<Article>()
                .in(Article::getId, distinctIds)
                .eq(Article::getIsDeleted, 0));
        if (articles == null || articles.isEmpty()) {
            throw new BusinessException(404, "目标文章不存在或已在回收站中");
        }

        assertCanManageArticles(articles, "安全验证未通过：您无权删除他人的作品");

        List<Long> existIds = articles.stream().map(Article::getId).collect(Collectors.toList());

        // 逻辑删除：仅置 is_deleted = 1，不清空标签/点赞/收藏关联，便于一键恢复
        this.update()
                .set("is_deleted", 1)
                .set("update_time", LocalDateTime.now())
                .in("id", existIds)
                .eq("is_deleted", 0)
                .update();

        // 事务提交后从 ES 下线搜索索引，并刷新前台分类/标签统计缓存
        TransactionAfterCommitUtils.runAfterCommit(() -> {
            for (Long articleId : existIds) {
                deleteEsDocumentSafely(articleId);
            }
            redisUtils.delete(Arrays.asList(TAG_LIST_KEY, CATEGORY_LIST_KEY));
        });
    }

    /**
     * 从回收站恢复单篇文章
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void restoreArticle(Long id) {
        restoreArticlesBatch(Collections.singletonList(id));
    }

    /**
     * 从回收站批量恢复文章（is_deleted: 1 -> 0）
     * 事务提交后：刷新分类/标签缓存，并对恢复后为已发布(status=1)的文章异步重建 ES 搜索索引
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void restoreArticlesBatch(List<Long> ids) {
        List<Long> distinctIds = sanitizeIds(ids, "请选择要恢复的文章");

        List<Article> recycledArticles = baseMapper.selectRecycledByIds(distinctIds);
        if (recycledArticles == null || recycledArticles.isEmpty()) {
            throw new BusinessException(404, "回收站中未找到目标文章");
        }

        assertCanManageArticles(recycledArticles, "安全验证未通过：您无权恢复他人的作品");

        List<Long> existIds = recycledArticles.stream().map(Article::getId).collect(Collectors.toList());
        baseMapper.restoreByIds(existIds);

        // 提前组装已发布文章的 ES 同步消息，待事务提交后投递 MQ 重建索引
        List<ArticleSyncSearchDTO> esSyncMessages = new ArrayList<>();
        for (Article article : recycledArticles) {
            if (Objects.equals(article.getStatus(), CommonConstants.Status.ARTICLE_PUBLISHED)) {
                String authorName = "匿名作者";
                if (article.getCreator() != null) {
                    User author = userService.getById(article.getCreator());
                    if (author != null) {
                        authorName = author.getUsername();
                    }
                }
                ArticleSyncSearchDTO syncMsg = new ArticleSyncSearchDTO();
                syncMsg.setId(article.getId());
                syncMsg.setTitle(article.getTitle());
                syncMsg.setSummary(article.getSummary());
                syncMsg.setAuthorName(authorName);
                syncMsg.setOssPath(article.getContent());
                esSyncMessages.add(syncMsg);
            }
        }

        TransactionAfterCommitUtils.runAfterCommit(() -> {
            redisUtils.delete(Arrays.asList(TAG_LIST_KEY, CATEGORY_LIST_KEY));
            for (ArticleSyncSearchDTO syncMsg : esSyncMessages) {
                try {
                    rabbitTemplate.convertAndSend(ARTICLE_SEARCH_EXCHANGE, ARTICLE_SEARCH_ROUTING_KEY, syncMsg);
                } catch (Exception mqErr) {
                    log.error("❌ [文章恢复] 事务提交后投递 ES 重建消息失败，文章ID: {}", syncMsg.getId(), mqErr);
                }
            }
        });
    }

    /**
     * 彻底物理删除单篇回收站文章（不可恢复）
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void purgeArticle(Long id) {
        purgeArticlesBatch(Collections.singletonList(id));
    }

    /**
     * 批量彻底物理删除回收站文章（仅允许清除已在回收站中的记录，级联清理关联表、ES与Redis缓存）
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void purgeArticlesBatch(List<Long> ids) {
        List<Long> distinctIds = sanitizeIds(ids, "请选择要彻底清除的文章");

        List<Article> recycledArticles = baseMapper.selectRecycledByIds(distinctIds);
        if (recycledArticles == null || recycledArticles.isEmpty()) {
            throw new BusinessException(404, "回收站中未找到目标文章（仅允许彻底清除回收站内的文章）");
        }

        assertCanManageArticles(recycledArticles, "安全验证未通过：您无权彻底清除他人的作品");

        List<Long> existIds = recycledArticles.stream().map(Article::getId).collect(Collectors.toList());

        // 1. 级联清理关联关系表（标签、点赞、收藏）
        articleTagService.remove(new LambdaQueryWrapper<ArticleTag>().in(ArticleTag::getArticleId, existIds));
        articleLikeMapper.delete(new LambdaQueryWrapper<ArticleLike>().in(ArticleLike::getArticleId, existIds));
        articleStarMapper.delete(new LambdaQueryWrapper<ArticleStar>().in(ArticleStar::getArticleId, existIds));

        // 2. 物理删除回收站文章本体
        baseMapper.physicalDeleteByIds(existIds);

        // 3. 事务提交后彻底清理 ES 索引与全部相关 Redis 缓存
        TransactionAfterCommitUtils.runAfterCommit(() -> {
            List<String> keysToDelete = new ArrayList<>();
            keysToDelete.add(TAG_LIST_KEY);
            keysToDelete.add(CATEGORY_LIST_KEY);
            List<String> dirtyMembers = new ArrayList<>();

            for (Long articleId : existIds) {
                deleteEsDocumentSafely(articleId);
                keysToDelete.add(KEY_VIEWS + articleId);
                keysToDelete.add(KEY_USER_LIKE + articleId);
                keysToDelete.add(KEY_USER_STAR + articleId);
                dirtyMembers.add(String.valueOf(articleId));
            }
            redisUtils.delete(keysToDelete);
            if (!dirtyMembers.isEmpty()) {
                redisUtils.sRemove(ARTICLE_METRICS_DIRTY_KEY, dirtyMembers.toArray());
            }
        });
    }

    private List<Long> sanitizeIds(List<Long> ids, String emptyMsg) {
        if (ids == null || ids.isEmpty()) {
            throw new BusinessException(400, emptyMsg);
        }
        List<Long> distinctIds = ids.stream()
                .filter(Objects::nonNull)
                .distinct()
                .collect(Collectors.toList());
        if (distinctIds.isEmpty()) {
            throw new BusinessException(400, emptyMsg);
        }
        return distinctIds;
    }

    private void assertCanManageArticles(List<Article> articles, String forbiddenMsg) {
        Long currentUserId = StpUtil.getLoginIdAsLong();
        if (StpUtil.hasRole("admin")) {
            return;
        }
        for (Article article : articles) {
            if (!Objects.equals(article.getCreator(), currentUserId)) {
                throw new BusinessException(403, forbiddenMsg);
            }
        }
    }

    /**
     * 快捷发布 / 转为草稿（0-草稿, 1-已发布），事务提交后同步 ES 索引与分类/标签缓存
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateArticleStatus(Long id, Integer status) {
        if (!Objects.equals(status, 0) && !Objects.equals(status, CommonConstants.Status.ARTICLE_PUBLISHED)) {
            throw new BusinessException(400, "非法文章状态：仅支持 0(草稿) 或 1(已发布)");
        }
        Article article = this.getById(id);
        if (article == null || Objects.equals(article.getIsDeleted(), 1)) {
            throw new BusinessException(404, "目标文章不存在或已在回收站中，请先恢复后再操作");
        }
        Long currentUserId = StpUtil.getLoginIdAsLong();
        if (!Objects.equals(article.getCreator(), currentUserId) && !StpUtil.hasRole("admin")) {
            throw new BusinessException(403, "安全验证未通过：您无权修改他人的作品");
        }

        if (Objects.equals(article.getStatus(), status)) {
            return;
        }

        this.update()
                .set("status", status)
                .set("update_time", LocalDateTime.now())
                .eq("id", id)
                .update();

        if (Objects.equals(status, CommonConstants.Status.ARTICLE_PUBLISHED)) {
            String authorName = "匿名作者";
            if (article.getCreator() != null) {
                User user = userService.getById(article.getCreator());
                if (user != null) {
                    authorName = user.getUsername();
                }
            }
            ArticleSyncSearchDTO syncMsg = new ArticleSyncSearchDTO();
            syncMsg.setId(id);
            syncMsg.setTitle(article.getTitle());
            syncMsg.setSummary(article.getSummary());
            syncMsg.setAuthorName(authorName);
            syncMsg.setOssPath(article.getContent());

            TransactionAfterCommitUtils.runAfterCommit(() -> {
                redisUtils.delete(TAG_LIST_KEY);
                redisUtils.delete(CATEGORY_LIST_KEY);
                try {
                    rabbitTemplate.convertAndSend(ARTICLE_SEARCH_EXCHANGE, ARTICLE_SEARCH_ROUTING_KEY, syncMsg);
                } catch (Exception mqErr) {
                    log.error("❌ [文章服务] 快捷发布后投递 ES 同步消息失败，文章ID: {}", id, mqErr);
                }
            });
        } else {
            TransactionAfterCommitUtils.runAfterCommit(() -> {
                redisUtils.delete(TAG_LIST_KEY);
                redisUtils.delete(CATEGORY_LIST_KEY);
                deleteEsDocumentSafely(id);
            });
        }
    }

    /**
     * 快捷切换文章置顶状态（0-取消置顶, 1-置顶）
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateArticleTop(Long id, Integer isTop) {
        if (!Objects.equals(isTop, 0) && !Objects.equals(isTop, 1)) {
            throw new BusinessException(400, "非法置顶状态：仅支持 0(取消置顶) 或 1(置顶)");
        }
        Article article = this.getById(id);
        if (article == null || Objects.equals(article.getIsDeleted(), 1)) {
            throw new BusinessException(404, "目标文章不存在或已在回收站中，请先恢复后再操作");
        }
        Long currentUserId = StpUtil.getLoginIdAsLong();
        if (!Objects.equals(article.getCreator(), currentUserId) && !StpUtil.hasRole("admin")) {
            throw new BusinessException(403, "安全验证未通过：您无权修改他人的作品");
        }

        this.update()
                .set("is_top", isTop)
                .set("update_time", LocalDateTime.now())
                .eq("id", id)
                .update();
    }

    /**
     * 动态解析并绑定标签（内置内存级去重校验，防大小写排序规则碰撞）
     */
    private void bindArticleTags(Long articleId, List<String> tagNames) {
        Set<Long> processedTagIds = new HashSet<>();

        for (String name : tagNames) {
            if (name == null || name.trim().isEmpty()) {
                continue;
            }
            String trimmedName = name.trim();

            Tag tag = tagService.getOne(
                    new LambdaQueryWrapper<Tag>().eq(Tag::getTagName, trimmedName)
            );
            if (tag == null) {
                tag = new Tag();
                tag.setTagName(trimmedName);
                tag.setCreateTime(LocalDateTime.now());
                tagService.save(tag);
            }

            if (processedTagIds.contains(tag.getId())) {
                continue;
            }
            processedTagIds.add(tag.getId());

            ArticleTag articleTag = new ArticleTag();
            articleTag.setArticleId(articleId);
            articleTag.setTagId(tag.getId());
            articleTagService.save(articleTag);
        }
    }

    /**
     * 🎯 增量指标落库方法：仅消费“脏文章集合”将变更过的 Redis 浏览量刷回 MySQL
     * （点赞/收藏已在操作时实时持久化至 MySQL，此处无需再从 Redis 覆盖，彻底杜绝缓存丢失导致归零）
     */
    @Override
    public void syncMetricsCacheToDatabase() {
        final int maxBatchCount = 5000;
        int syncedCount = 0;

        for (int i = 0; i < maxBatchCount; i++) {
            Object rawArticleId = redisUtils.sPop(ARTICLE_METRICS_DIRTY_KEY);
            if (rawArticleId == null) {
                break;
            }

            String articleIdStr = String.valueOf(rawArticleId);
            Long articleId;
            try {
                articleId = Long.parseLong(articleIdStr);
            } catch (NumberFormatException e) {
                log.warn("⚠️ [指标落库] 脏集合中存在非法 articleId: [{}]，已丢弃", articleIdStr);
                continue;
            }

            try {
                Long latestViews = null;
                Object rawViews = redisUtils.get(KEY_VIEWS + articleId);
                if (rawViews instanceof Number num) {
                    latestViews = num.longValue();
                } else if (rawViews != null) {
                    latestViews = Long.parseLong(String.valueOf(rawViews));
                }

                if (latestViews == null) {
                    continue;
                }
                this.update().set("views", latestViews).eq("id", articleId).update();
                syncedCount++;
            } catch (Exception e) {
                log.error("🚨 [指标落库失败] 文章ID: [{}]，已重新放回脏集合等待下次重试", articleId, e);
                redisUtils.sAdd(ARTICLE_METRICS_DIRTY_KEY, articleIdStr);
            }
        }

        if (syncedCount > 0) {
            log.info("📊 [指标落库完成] 本次增量持久化浏览量文章数: {}", syncedCount);
        }
    }

    /**
     * 前台搜索文章（仅检索已发布 status = 1，限制单页最大返回 20 条）
     */
    @Override
    public List<ArticleDocument> searchArticles(String keyword) {
        HighlightParameters parameters = HighlightParameters.builder()
                .withPreTags("<span class='text-pink-500 font-bold'>")
                .withPostTags("</span>")
                .build();

        Highlight highlight = new Highlight(parameters, List.of(
                new HighlightField("title"),
                new HighlightField("content")
        ));

        HighlightQuery highlightQuery = new HighlightQuery(highlight, ArticleDocument.class);

        NativeQuery query = NativeQuery.builder()
                .withQuery(q -> q
                        .bool(b -> b
                                // 强制过滤已发布状态，避免草稿/下架文档暴露
                                .filter(f -> f.term(t -> t.field("status").value(CommonConstants.Status.ARTICLE_PUBLISHED)))
                                .should(List.of(
                                        Query.of(q1 -> q1.matchPhrase(m -> m.field("title").query(keyword))),
                                        Query.of(q2 -> q2.matchPhrase(m -> m.field("content").query(keyword)))
                                ))
                                .minimumShouldMatch("1")
                        )
                )
                .withPageable(PageRequest.of(0, 20))
                .withHighlightQuery(highlightQuery)
                .build();

        SearchHits<ArticleDocument> searchHits = elasticsearchOperations.search(query, ArticleDocument.class);

        return searchHits.getSearchHits().stream().map(hit -> {
            ArticleDocument doc = hit.getContent();

            List<String> highlightTitle = hit.getHighlightField("title");
            if (highlightTitle != null && !highlightTitle.isEmpty()) {
                doc.setTitle(highlightTitle.get(0));
            }

            List<String> highlightContent = hit.getHighlightField("content");
            if (highlightContent != null && !highlightContent.isEmpty()) {
                String joinedContent = String.join(" ... ", highlightContent)
                        .replaceAll("[#*`]", "")
                        .replaceAll("(?m)^\\s*>\\s*", "")
                        .replaceAll("(?<!text-pink|font)-(?!500|bold|[a-zA-Z])", "");
                doc.setContent(joinedContent);
            } else {
                if (doc.getContent() != null && doc.getContent().length() > 150) {
                    doc.setContent(doc.getContent().substring(0, 150) + "...");
                }
            }

            return doc;
        }).collect(Collectors.toList());
    }

    /**
     * 判断用户是否点赞了指定文章：优先查 Redis Set，缓存不存在时回源 MySQL tb_article_like
     */
    private boolean hasUserLikedArticle(Long articleId, Long userId) {
        String redisKey = KEY_USER_LIKE + articleId;
        String userStr = String.valueOf(userId);
        if (Boolean.TRUE.equals(redisUtils.hasKey(redisKey))) {
            return Boolean.TRUE.equals(redisUtils.sIsMember(redisKey, userStr));
        }
        // Redis 未命中时回源 MySQL 并懒加载重建该文章的点赞用户集合
        List<ArticleLike> likes = articleLikeMapper.selectList(
                new LambdaQueryWrapper<ArticleLike>().eq(ArticleLike::getArticleId, articleId));
        if (likes == null || likes.isEmpty()) {
            return false;
        }
        String[] userIds = likes.stream().map(l -> String.valueOf(l.getUserId())).toArray(String[]::new);
        redisUtils.sAdd(redisKey, (Object[]) userIds);
        return likes.stream().anyMatch(l -> Objects.equals(l.getUserId(), userId));
    }

    /**
     * 判断用户是否收藏了指定文章：优先查 Redis Set，缓存不存在时回源 MySQL tb_article_star
     */
    private boolean hasUserStarredArticle(Long articleId, Long userId) {
        String redisKey = KEY_USER_STAR + articleId;
        String userStr = String.valueOf(userId);
        if (Boolean.TRUE.equals(redisUtils.hasKey(redisKey))) {
            return Boolean.TRUE.equals(redisUtils.sIsMember(redisKey, userStr));
        }
        List<ArticleStar> stars = articleStarMapper.selectList(
                new LambdaQueryWrapper<ArticleStar>().eq(ArticleStar::getArticleId, articleId));
        if (stars == null || stars.isEmpty()) {
            return false;
        }
        String[] userIds = stars.stream().map(s -> String.valueOf(s.getUserId())).toArray(String[]::new);
        redisUtils.sAdd(redisKey, (Object[]) userIds);
        return stars.stream().anyMatch(s -> Objects.equals(s.getUserId(), userId));
    }

    /**
     * 安全删除 ES 中的文章索引文档（容错记录日志，不影响主流程）
     */
    private void deleteEsDocumentSafely(Long articleId) {
        try {
            elasticsearchOperations.delete(String.valueOf(articleId), ArticleDocument.class);
        } catch (Exception e) {
            log.error("❌ [ES索引清理失败] 删除文章搜索文档异常，文章ID: {}", articleId, e);
        }
    }
}
