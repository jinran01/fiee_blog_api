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
import com.fiee.blog.modules.article.entity.ArticleTag;
import com.fiee.blog.modules.article.entity.Tag;
import com.fiee.blog.modules.article.mapper.CategoryMapper;
import com.fiee.blog.modules.article.model.dto.AdjacentArticleDTO;
import com.fiee.blog.modules.article.model.dto.ArticleDTO;
import com.fiee.blog.modules.article.model.dto.ArticleSyncSearchDTO;
import com.fiee.blog.modules.article.model.vo.ArticleDetailVO;
import com.fiee.blog.modules.article.model.vo.ArticleListVO;
import com.fiee.blog.modules.article.param.ArticleQueryParam;
import com.fiee.blog.modules.article.mapper.ArticleMapper;
import com.fiee.blog.modules.article.service.ArticleService;
import com.fiee.blog.modules.article.service.ArticleTagService;
import com.fiee.blog.modules.article.service.TagService;
import com.fiee.blog.modules.system.entity.User;
import com.fiee.blog.modules.system.service.UserService;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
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
* @createDate 2026-06-13 17:03:11
*/
@Service
public class ArticleServiceImpl extends ServiceImpl<ArticleMapper, Article>
    implements ArticleService {
    @Autowired
    private  UserService userService;
    @Autowired
    private TagService tagService;
    @Autowired
    private ArticleTagService articleTagService;
    @Autowired
    private com.fiee.blog.utils.RedisUtils redisUtils;
    @Autowired
    private CategoryMapper categoryMapper;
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
        // 1. 将 DTO 的数据拷贝到 Entity 对象中
        BeanUtils.copyProperties(dto, article);
        article.setIsTop(dto.getIstop());

        // 获取当前登录的用户 ID 作为创作者
        Long currentUserId = StpUtil.getLoginIdAsLong();

        if (dto.getId() == null) {
            // ================= 新增文章分支 =================
            article.setCreator(currentUserId);
            article.setIsTop(dto.getIstop() == null ? 0 : dto.getIstop());
            article.setCreateTime(LocalDateTime.now());
            article.setUpdateTime(LocalDateTime.now());
            // 写入 tb_article 表
            this.save(article);
        } else {
            // ================= 更新文章分支 =================
            // 校验权限：防止越权修改他人文章
            Article oldArticle = this.getById(dto.getId());
            if (oldArticle == null) {
                throw new BusinessException(404,"目标文章不存在或已被移除");
            }
            if (!oldArticle.getCreator().equals(currentUserId)) {
                throw new BusinessException(403,"安全验证未通过：您无权修改他人的作品");
            }
            // 把原文章的 creator 重新赋给新组装的实体，防止属性丢失
            article.setCreator(oldArticle.getCreator());
            article.setIsTop(dto.getIstop() == null ? oldArticle.getIsTop() : dto.getIstop());
            article.setUpdateTime(LocalDateTime.now());
            // 更新 tb_article 表
            this.updateById(article);

            // 清理原有的文章-标签关联关系，用于后续重新绑定
            articleTagService.remove(new LambdaQueryWrapper<ArticleTag>().eq(ArticleTag::getArticleId, article.getId()));
        }

        // 2. 🎯 处理多对多标签绑定逻辑 (若前端提交了 tags)
        if (dto.getTags() != null && !dto.getTags().isEmpty()) {
            this.bindArticleTags(article.getId(), dto.getTags());
        }
        redisUtils.delete(CommonConstants.Redis.TAG_LIST_KEY);
        redisUtils.delete(CommonConstants.Redis.CATEGORY_LIST_KEY);

        if (article.getStatus() != null && article.getStatus() == 1) {
            try {
                // 根据创建者 ID 获取作者昵称（如果你的 DTO 或文章表里没有直接存昵称的话）
                String authorName = "匿名作者";
                if (userService != null) {
                    User user = userService.getById(article.getCreator());
                    if (user != null) {
                        authorName = user.getUsername();
                    }
                }

                // 组装轻量化的搜索同步 DTO
                ArticleSyncSearchDTO syncMsg = new ArticleSyncSearchDTO();
                syncMsg.setId(article.getId());
                syncMsg.setTitle(article.getTitle());
                syncMsg.setSummary(article.getSummary());
                syncMsg.setAuthorName(authorName);
                // 🎯 这里的 article.getContent() 已经是前端传上来的、存放在 MySQL 中的 OSS 相对路径
                syncMsg.setOssPath(article.getContent());

                // 发送至 RabbitMQ 交换机
                rabbitTemplate.convertAndSend(
                        ARTICLE_SEARCH_EXCHANGE,
                        ARTICLE_SEARCH_ROUTING_KEY,
                        syncMsg
                );
            } catch (Exception e) {
                // 🛡️ 仅打印错误日志，绝不因为引入了搜索或 MQ 的异常去导致前面的 MySQL 事务回滚
                log.error("❌ [文章服务] 发送文章同步消息至 RabbitMQ 失败，文章ID: " + article.getId(), e);
            }
        }
        return article.getId();
    }


    @Override
    public IPage<ArticleListVO> getArticlePage(ArticleQueryParam queryParam) {
        // 1. 利用 BasePageParam 提供的方法直接构建分页对象
        Page<ArticleListVO> page = queryParam.buildPage();
        // 2. 直接调用 Mapper 层的联表查询 SQL
        // MyBatis-Plus 分页插件会自动拦截该方法并处理分页参数
        return baseMapper.selectArticlePage(page, queryParam);
    }

    /**
     * 🎯 实现：根据文章 ID 组装详情数据 (含关联标签多表捞取)
     */
    @Override
    public ArticleDetailVO getArticleDetail(Long articleId) {
        // 1. 查询文章基础实体
        Article article = this.getById(articleId);
        if (article == null) {
            throw new BusinessException(400,"该文章数据流失，无法载入编辑");
        }
        // 从redis中获取文章浏览量
        String views = String.valueOf(redisUtils.<Long>get(KEY_VIEWS + articleId)==null?"0":redisUtils.<Long>get(KEY_VIEWS + articleId));
        Long currentViews = views == null ? 0L : Long.parseLong(views);
        // 如果 Redis 中之前是空的，第一次初始化时要把数据库里的基础基数加上
        if (currentViews == 0L) {
            redisUtils.set(KEY_VIEWS + articleId, article.getViews());
//            currentViews = article.getViews() + 1;
        }
        // 1. Redis 线程安全原子自增：浏览量增加 1 次
        currentViews = redisUtils.incr(KEY_VIEWS + articleId,1L);
        // 2. 拷贝基础属性
        ArticleDetailVO detailVO = new ArticleDetailVO();
        BeanUtils.copyProperties(article, detailVO);
        detailVO.setIstop(article.getIsTop());
        User author = userService.getById(detailVO.getCreator());
        detailVO.setNickname(author.getNickname());
        detailVO.setAvatar(author.getAvatar());
        detailVO.setCategoryName(categoryMapper.selectById(detailVO.getCategoryId()).getCategoryName());
        detailVO.setViews(currentViews != null ? currentViews : article.getViews());
        //TODO 优化这段代码，现在是当缓存清空后数据的点赞，收藏数都会被重置
        Long likesCount = redisUtils.sSize(KEY_USER_LIKE + articleId);
        detailVO.setLikes(likesCount != null && likesCount > 0 ? likesCount : article.getLikes());
        Long starsCount = redisUtils.sSize(KEY_USER_STAR + articleId);
        detailVO.setStars(starsCount != null && starsCount > 0 ? starsCount : article.getStars());

        // 3. 连表查询并绑定对应的标签名称列表 (免去循环查库带来的 N+1 损耗)
        List<String> tags = baseMapper.selectTagNamesByArticleId(articleId);
        detailVO.setTags(tags != null ? tags : new ArrayList<>());

        // 4. 智能审计鉴权状态：反显当前用户是否已点赞、已收藏
        if (StpUtil.isLogin()){
            Object loginId = StpUtil.getLoginId();
            Boolean isLiked = redisUtils.sIsMember(KEY_USER_LIKE + articleId, loginId);
            detailVO.setIsLiked(Boolean.TRUE.equals(isLiked));

            Boolean isStarred = redisUtils.sIsMember(KEY_USER_STAR + articleId, loginId);
            detailVO.setIsStarred(Boolean.TRUE.equals(isStarred));
        }


        Map<String, AdjacentArticleDTO> result = new HashMap<>();
        // 5. 获取上一篇博文 (创建时间小于当前博文且按时间倒序排第 1 条)
        Article prev = this.getOne(new LambdaQueryWrapper<Article>()
                .lt(Article::getId, articleId) // 如果你的ID是自增或雪花算法，可以用 lt 递减判定
                .eq(Article::getStatus, 1)
                .orderByDesc(Article::getId)
                .last("LIMIT 1"));

        // 6. 获取下一篇博文 (创建时间大于当前博文且按时间正序排第 1 条)
        Article next = this.getOne(new LambdaQueryWrapper<Article>()
                .gt(Article::getId, articleId)
                .eq(Article::getStatus, 1)
                .orderByAsc(Article::getId)
                .last("LIMIT 1"));

        result.put("prev", prev != null ? new AdjacentArticleDTO(prev.getId(), prev.getTitle()) : null);
        result.put("next", next != null ? new AdjacentArticleDTO(next.getId(), next.getTitle()) : null);

        detailVO.setAdjacentArticle(result);

        return detailVO;
    }
    @Override
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> toggleLike(Long articleId) {
        String key = KEY_USER_LIKE + articleId;
        if (!StpUtil.isLogin()) {
            throw new NotLoginException("未登录",null,null);
        }
        Object loginId = StpUtil.getLoginId();
        String userStr = String.valueOf(loginId);

        // 检查该用户是否点赞过
        Boolean hasLiked = redisUtils.sIsMember(key, userStr);
        boolean likedAction;

        if (Boolean.TRUE.equals(hasLiked)) {
            // 已点赞过，本次动作代表【取消点赞】
            redisUtils.sRemove(key, userStr);
            likedAction = false;
        } else {
            // 未点赞，本次动作代表【确认点赞】
            redisUtils.sAdd(key, userStr);
            likedAction = true;
        }

        // 获取最新点赞总数
        Long totalLikes = redisUtils.sSize(key);
        Long finalLikes = totalLikes != null ? totalLikes : 0L;

        // 🟢 增量异步/同步更新 MySQL 基础表，防止缓存和关系彻底丢失
        this.update().set("likes", finalLikes).eq("id", articleId).update();

        Map<String, Object> result = new HashMap<>();
        result.put("isLiked", likedAction);
        result.put("likes", finalLikes);
        return result;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> toggleStar(Long articleId) {

        String key = KEY_USER_STAR + articleId;

        if (!StpUtil.isLogin()) {
            throw new NotLoginException("未登录",null,null);
        }
        Object loginId = StpUtil.getLoginId();
        String userStr = String.valueOf(loginId);

        Boolean hasStarred = redisUtils.sIsMember(key, userStr);
        boolean starredAction;

        if (Boolean.TRUE.equals(hasStarred)) {
            redisUtils.sRemove(key, userStr);
            starredAction = false;
        } else {
            redisUtils.sAdd(key, userStr);
            starredAction = true;
        }

        Long totalStars = redisUtils.sSize(key);
        int finalStars = totalStars != null ? totalStars.intValue() : 0;

        this.update().set("stars", finalStars).eq("id", articleId).update();

        Map<String, Object> result = new HashMap<>();
        result.put("isStarred", starredAction);
        result.put("stars", finalStars);
        return result;
    }
    /**
     * 🎯 新增：删除文章及其关联关系（带有严格的安全校验与事务机制）
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteArticle(Long id) {
        // 1. 查询文章实体是否存在
        Article article = this.getById(id);
        if (article == null) {
            throw new BusinessException("目标文章不存在或已被删除");
        }

        // 2. 严格的身份核验（防越权物理破坏他人文章）
        Long currentUserId = StpUtil.getLoginIdAsLong();
        if (!article.getCreator().equals(currentUserId)) {
            throw new BusinessException("安全验证未通过：您无权删除他人的作品");
        }

        // 3. 级联清理 tb_article_tag 关联表关系数据
        baseMapper.deleteArticleTagsByArticleId(id);

        // 6. 执行本体删除
        this.removeById(id);
    }


    /**
     * 动态解析并绑定标签
     * 🎯 已更新：加入内存级去重校验，完美防止大小写数据库排序规则碰撞或前端数据重复导致的联合主键冲突
     *
     * @param articleId 文章ID
     * @param tagNames  前台传来的标签名称集合 (如: ["Vue3", "vue3", "Spring Boot"])
     */
    private void bindArticleTags(Long articleId, List<String> tagNames) {
        // 🎯 核心修改：定义 Set 集合，用于追踪和缓存本篇文章已成功持久化的 tagId
        Set<Long> processedTagIds = new HashSet<>();

        for (String name : tagNames) {
            if (name == null || name.trim().isEmpty()) {
                continue;
            }
            String trimmedName = name.trim();

            // 1. 查询标签表中是否已经存在该名称的标签
            Tag tag = tagService.getOne(
                    new LambdaQueryWrapper<Tag>().eq(Tag::getTagName, trimmedName)
            );

            // 2. 如果标签不存在，则自动在 tb_tag 表中创建该新标签
            if (tag == null) {
                tag = new Tag();
                tag.setTagName(trimmedName);
                tag.setCreateTime(LocalDateTime.now());
                tagService.save(tag);
            }

            // 3. 🎯 防重过滤：如果解析出的 tagId 已经在本篇文章的当前事务中处理过，直接跳过！
            // 这能完美解决前端同时传入 ["Vue3", "vue3"] 时，因 MySQL 排序规则大小写不敏感导致指向同一个 TagID，从而触发的主键冲突
            if (processedTagIds.contains(tag.getId())) {
                continue;
            }
            processedTagIds.add(tag.getId());

            // 4. 将唯一的两两关系记录到中间表
            ArticleTag articleTag = new ArticleTag();
            articleTag.setArticleId(articleId);
            articleTag.setTagId(tag.getId());
            articleTagService.save(articleTag);
        }
    }

    /**
     * 🎯 核心高阶落库方法：将 Redis 缓存数据持久化冲刷进 MySQL 数据库
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void syncMetricsCacheToDatabase() {
//        log.info("📡 [缓存持久化中枢]：开始执行 Redis 数据与 MySQL 物理落库计划...");

        // 1. 刷浏览量：由于 views 键槽存储的是 String 格式（KEY_VIEWS + articleId）
        // 我们利用 redisTemplate 提取匹配该前缀的所有实体键（你可以在 RedisUtils 中加个获取 Keys 的方法，此处直接示范原生或通过工具类调用）
        Set<String> viewKeys = redisUtils.keys(KEY_VIEWS + "*");

        if (viewKeys != null && !viewKeys.isEmpty()) {
//            int viewSyncCount = 0;
            for (String viewKey : viewKeys) {
                try {
                    // 从 Key 中脱水解析出 articleId
                    String articleIdStr = viewKey.substring(KEY_VIEWS.length());
                    Long articleId = Long.parseLong(articleIdStr);

                    // 提取最新的物理计数量
                    Integer latestViews = redisUtils.get(viewKey);
                    if (latestViews != null) {
                        // 增量/全量刷回 MySQL 表
                        this.update().set("views", latestViews).eq("id", articleId).update();
//                        viewSyncCount++;
                    }
                } catch (Exception e) {
                    log.error("🚨 浏览量同步发生异常，Key: {}");
                }
            }
//            log.info("📊 成功将 [{}] 篇博文的最新【浏览量】信号持久化写入数据库。", viewSyncCount);
        }

        // 2. 刷点赞数 & 收藏数：由于点赞和收藏采用的是高可用去重的 Set 集合结构
        // 我们可以同样拉取对应的 Set 键槽
        Set<String> likeKeys = redisUtils.keys(KEY_USER_LIKE + "*");
        if (likeKeys != null && !likeKeys.isEmpty()) {
//            int likeSyncCount = 0;
            for (String likeKey : likeKeys) {
                try {
                    String articleIdStr = likeKey.substring(KEY_USER_LIKE.length());
                    Long articleId = Long.parseLong(articleIdStr);

                    // 直接原子调取 sSize 计数
                    Long totalLikes = redisUtils.sSize(likeKey);
                    if (totalLikes != null) {
                        this.update().set("likes", totalLikes.intValue()).eq("id", articleId).update();
//                        if (update) {
//                            likeSyncCount++;
//                        }
                    }
                } catch (Exception e) {
//                    log.error("🚨 点赞数同步异常，Key: {}", likeKey, e);
                }
            }
//            log.info("📊 成功将 [{}] 篇博文的最新【点赞数】信号持久化写入数据库。", likeSyncCount);
        }

        // 3. 刷收藏数
        Set<String> starKeys = redisUtils.keys(KEY_USER_STAR + "*");
        if (starKeys != null && !starKeys.isEmpty()) {
//            int starSyncCount = 0;
            for (String starKey : starKeys) {
                try {
                    String articleIdStr = starKey.substring(KEY_USER_STAR.length());
                    Long articleId = Long.parseLong(articleIdStr);

                    Long totalStars = redisUtils.sSize(starKey);
                    if (totalStars != null) {
                        this.update().set("stars", totalStars.intValue()).eq("id", articleId).update();
//                        if (update) {
//                            starSyncCount++;
//                        }
                    }
                } catch (Exception e) {
//                    log.error("🚨 收藏数同步异常，Key: {}", starKey, e);
                }
            }
//            log.info("📊 成功将 [{}] 篇博文的最新【收藏数】信号持久化写入数据库。", starSyncCount);
        }
    }

    /**
     * 前台搜索文章
     * @param keyword
     * @return
     */
    public List<ArticleDocument> searchArticles(String keyword) {
        // 1 & 2. 保持你的高亮标签和字段组装不变...
        HighlightParameters parameters = HighlightParameters.builder()
                .withPreTags("<span class='text-pink-500 font-bold'>") // 🎯 换成具体的 Tailwind 类名，避免样式不生效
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
                                // 🎯 修复核心：使用 List.of() 组装多字段的 matchPhrase 条件
                                .should(List.of(
                                        Query.of(q1 -> q1.matchPhrase(m -> m.field("title").query(keyword))),
                                        Query.of(q2 -> q2.matchPhrase(m -> m.field("content").query(keyword)))
                                ))
                                .minimumShouldMatch("1")
                        )
                )
                .withHighlightQuery(highlightQuery)
                .build();

        SearchHits<ArticleDocument> searchHits = elasticsearchOperations.search(query, ArticleDocument.class);

        // 🎯 核心重写第 6 步：高保真提取，防止截断乱码
        return searchHits.getSearchHits().stream().map(hit -> {
            ArticleDocument doc = hit.getContent();

            // 处理标题
            List<String> highlightTitle = hit.getHighlightField("title");
            if (highlightTitle != null && !highlightTitle.isEmpty()) {
                doc.setTitle(highlightTitle.get(0));
            }

            // 处理正文：不要破坏原有的 doc.content！
            List<String> highlightContent = hit.getHighlightField("content");
            if (highlightContent != null && !highlightContent.isEmpty()) {
                String joinedContent = String.join(" ... ", highlightContent);

                // 🎯 规范化修复三部曲：只洗垃圾，不碰标签
                joinedContent = joinedContent
                        // 1. 物理抹除 Markdown 专属的特殊排版碎渣（井号、星号、反引号）
                        .replaceAll("[#*`]", "")

                        // 2. 只抹除位于行首的 Markdown 引用大于号（?m 代表多行匹配，^ 代表行首），不误伤 HTML 的 >
                        .replaceAll("(?m)^\\s*>\\s*", "")

                        // 3. 核心修正：只抹除两边是空格的、或者是孤立的破折号/减号（例如文章里的分隔线或连字符）
                        // 使用断言：确保这个减号前后不是标签里的关键字符（不属于 text-pink-500 或 font-bold）
                        .replaceAll("(?<!text-pink|font)-(?!500|bold|[a-zA-Z])", "");

                doc.setContent(joinedContent);
            }else {
                // 如果正文没匹配到高亮，截取原正文前 150 个字作为大底兜底，确保绝对不会出现空白或乱码
                if (doc.getContent() != null && doc.getContent().length() > 150) {
                    doc.setContent(doc.getContent().substring(0, 150) + "...");
                }
            }

            return doc;
        }).collect(Collectors.toList());
    }
}





