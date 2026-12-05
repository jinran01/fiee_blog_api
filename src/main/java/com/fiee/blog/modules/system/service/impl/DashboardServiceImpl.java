package com.fiee.blog.modules.system.service.impl;


import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.fiee.blog.modules.article.entity.Article;
import com.fiee.blog.modules.article.entity.Comment;
import com.fiee.blog.modules.article.entity.Message;
import com.fiee.blog.modules.article.mapper.ArticleMapper;
import com.fiee.blog.modules.article.mapper.CommentMapper;
import com.fiee.blog.modules.article.mapper.MessageMapper;
import com.fiee.blog.modules.system.entity.FriendLink;
import com.fiee.blog.modules.system.entity.User;
import com.fiee.blog.modules.system.entity.VisitLog;
import com.fiee.blog.modules.system.mapper.FriendLinkMapper;
import com.fiee.blog.modules.system.mapper.UserMapper;
import com.fiee.blog.modules.system.model.vo.DashboardStatsVO;
import com.fiee.blog.modules.system.model.vo.TodoSummaryVO;
import com.fiee.blog.modules.system.service.DashboardService;
import com.fiee.blog.modules.system.service.VisitLogService;
import com.fiee.blog.utils.RedisUtils;
import com.fiee.blog.utils.RelativeTimeUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.ZSetOperations;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;


import static com.fiee.blog.common.constant.CommonConstants.Redis.*;

@Service
public class DashboardServiceImpl implements DashboardService {

    // 注入你各个模块的 Mapper，例如 articleMapper, commentMapper 等
    // @Autowired private ArticleMapper articleMapper;
    @Autowired
    private VisitLogService visitLogService;
    @Autowired
    private ArticleMapper articleMapper;
    @Autowired
    private UserMapper userMapper;
    @Autowired
    private CommentMapper commentMapper;
    @Autowired
    private FriendLinkMapper friendLinkMapper;
    @Autowired
    private MessageMapper messageMapper;
    @Autowired
    private RedisUtils redisUtils;
    @Override
    public DashboardStatsVO getGlobalStats() {
        DashboardStatsVO vo = new DashboardStatsVO();

        // 1. 组装核心指标 (Metrics)
        DashboardStatsVO.MetricsVO metrics = new DashboardStatsVO.MetricsVO();

// 1. 📝 统计文章总数（过滤掉回收站 is_delete = 1 的文章）
        Long articleCount = articleMapper.selectCount(
                new LambdaQueryWrapper<Article>().eq(Article::getIsDeleted, 0)
        );
        metrics.setArticleCount(articleCount != null ? articleCount.intValue() : 0);

        // 2. 👥 统计注册用户总数（过滤掉被禁用的用户，status = 1 代表正常）
        Long userCount = userMapper.selectCount(
                new LambdaQueryWrapper<User>().eq(User::getStatus, 1)
        );
        metrics.setUserCount(userCount != null ? userCount.intValue() : 0);

        // 3. 💬 统计评论总数（直接从评论表统计总量，或者优先从 Redis 全局计数器中拿）
        Long commentCount = commentMapper.selectCount(new LambdaQueryWrapper<Comment>());
        metrics.setCommentCount(commentCount != null ? commentCount.intValue() : 0);

        // 4. 👁️ 统计全站总浏览量（🔥 核心高并发处理）
// 4. 👁️ 统计全站总浏览量
        Integer totalViews = redisUtils.get(TOTAL_PV_KEY);

        if (totalViews == null) {
            // 🎯 核心修正：使用 selectMaps 查出来的其实是个 List
            List<Map<String, Object>> mapList = articleMapper.selectMaps(
                    new QueryWrapper<Article>()
                            .select("SUM(views) as total_views")
                            .eq("is_deleted", 0)
            );

            // 判空并安全地从 List 的第一项 (index 0) 捞出 SUM 的结果
            if (mapList != null && !mapList.isEmpty() && mapList.getFirst() != null && mapList.getFirst().get("total_views") != null) {
                totalViews = Integer.parseInt(String.valueOf(mapList.getFirst().get("total_views")));
            } else {
                totalViews = 0;
            }
            // 同步回 Redis 缓存 10 分钟
            redisUtils.set(TOTAL_PV_KEY, totalViews, 10, TimeUnit.MINUTES);
        }
        metrics.setViewCount(totalViews);
        vo.setMetrics(metrics);

        // 2. 组装最近文章列表 (Recent Articles)ARTICLE_VIEW_COUNT_PREFIX
        // 1. 🎯 直接调用 XML 的多表联查，拿回带有初步数据的 VO 列表
        List<DashboardStatsVO.RecentArticleVO> recentArticles = articleMapper.selectRecentArticles();
        // 2. ⚡ 动态二次加工：融合 Redis 实时数据与人性化时间
        recentArticles.forEach(item -> {
            // 假设你在 VO 里临时加了一个用于过渡的 getTitle() 或者是根据标题/ID换取 Redis Key
            // 这里为了精准拿到 Redis Key，建议在 XML 的 SQL 里顺便把 a.id AS id 查出来给 VO 接收
            if (item.getId() != null) {
                String viewKey = ARTICLE_VIEW_COUNT_PREFIX + item.getId();
                Integer realViews = redisUtils.get(viewKey);
                if (realViews != null) {
                    item.setViews(realViews); // 🚀 刷入 Redis 实时未落库的浏览量
                }
            }

            // 3. ✨ 将 LocalDateTime 转换为 "2小时前" / "昨天" 等人性化字样
            if (item.getCreateTime() != null) {
                item.setTime(RelativeTimeUtils.format(item.getCreateTime()));
            }
        });
        vo.setRecentArticles(recentArticles);

        // 3. 组装全国访客地域分布 (Visitor Data)
        // 1. 🔍 尝试从 Redis ZSet 中获取数据（从大到小获取全部成员与其对应的 score）
        // reverseRangeWithScores 代表降序获取（相当于 ORDER BY value DESC）
        Set<ZSetOperations.TypedTuple<Object>> cachedTuples = redisUtils.zReverseRangeWithScores(DASHBOARD_PV_KEY, 0, -1);

        if (cachedTuples != null && !cachedTuples.isEmpty()) {
//            log.info("🚀 命中 Redis ZSet 缓存，直接反序列化返回有序地域分布");
            List<DashboardStatsVO.StatItemVO> visitorData = new ArrayList<>();
            for (ZSetOperations.TypedTuple<Object> tuple : cachedTuples) {
                DashboardStatsVO.StatItemVO item = new DashboardStatsVO.StatItemVO();
                item.setName(String.valueOf(tuple.getValue())); // 获取省份名称
                item.setValue(tuple.getScore() != null ? tuple.getScore().intValue() : 0); // 获取访问量
                visitorData.add(item);
            }
            vo.setVisitorData(visitorData);
        }else {
            //        log.info("🗄️ ZSet 缓存未命中，触发数据库聚合统计并刷入 Redis...");
            // 2. 🧱 执行 MyBatis-Plus 聚合查询
            QueryWrapper<VisitLog> queryWrapper = new QueryWrapper<>();
            queryWrapper.select("province AS name", "COUNT(id) AS value")
                    .ne("province", "未知")
                    .groupBy("province");
            // 💡 注意：这里不需要在 SQL 里写 orderByDesc 了，因为往 ZSet 里放完后自带排序功能

            List<Map<String, Object>> mapList = visitLogService.listMaps(queryWrapper);

            // 3. 🔄 转换为前端需要的 List<StatItemVO>
            List<DashboardStatsVO.StatItemVO> visitorData = mapList.stream().map(map -> {
                DashboardStatsVO.StatItemVO item = new DashboardStatsVO.StatItemVO();
                item.setName(String.valueOf(map.get("name")));
                item.setValue(Integer.parseInt(String.valueOf(map.get("value"))));
                return item;
            }).toList();

            // 4. 💾 核心步骤：循环写入 Redis 的 ZSet 结构中
            if (!visitorData.isEmpty()) {
                for (DashboardStatsVO.StatItemVO item : visitorData) {
                    // 参数依次为：Key, Member(省份名), Score(访问次数)
                    redisUtils.zAdd(DASHBOARD_PV_KEY, item.getName(), item.getValue());
                }
                // 🛡️ 为防止常驻内存数据变脏，建议同样设置一个兜底过期时间（比如 10 分钟）
                redisUtils.expire(DASHBOARD_PV_KEY, 10, TimeUnit.MINUTES);
            }

            // 5. 🛠️ 由于刚写进 ZSet 是无序打散输入的，最终返回给前端时，
            // 为了保证严格降序，建议直接从刚建好的 ZSet 里捞一把返回，或者在 Java 内存中手动 sort 一下
            List<DashboardStatsVO.StatItemVO> collect = visitorData.stream()
                    .sorted((o1, o2) -> o2.getValue().compareTo(o1.getValue()))
                    .toList();
            vo.setVisitorData(collect);
        }




        // 4. 组装分类占比 (Category Data)
        // ================== 核心实现开始 ==================

        // 1. 🔍 调用带分数的工具类方法，一步到位降序获取缓存中的分类和对应文章数
        // 0 到 -1 代表获取全部成员与分数
        Set<org.springframework.data.redis.core.ZSetOperations.TypedTuple<Object>> category_cachedTuples =
                redisUtils.zReverseRangeWithScores(DASHBOARD_CATEGORY_KEY, 0, -1);

        List<DashboardStatsVO.StatItemVO> categoryData = new ArrayList<>();

        // 2. 🎯 判断是否命中 Redis ZSet 缓存（集合不为空且长度大于 0）
        if (category_cachedTuples != null && !category_cachedTuples.isEmpty()) {
            // 🚀 命中缓存：直接遍历解析并组装返回
            for (org.springframework.data.redis.core.ZSetOperations.TypedTuple<Object> tuple : category_cachedTuples) {
                DashboardStatsVO.StatItemVO item = new DashboardStatsVO.StatItemVO();
                item.setName(String.valueOf(tuple.getValue())); // 拿到分类名称
                item.setValue(tuple.getScore() != null ? tuple.getScore().intValue() : 0); // 拿到文章数量
                categoryData.add(item);
            }
        } else {
            // 🗄️ 缓存未命中：触发数据库多表聚合查询
            // 💡 提示：可以在 XML 的 SQL 尾部加上 ORDER BY value DESC，让数据库先排好序
            categoryData = articleMapper.selectCategoryStats();

            // 3. 💾 将查询结果同步刷入 Redis ZSet 中
            if (categoryData != null && !categoryData.isEmpty()) {
                for (DashboardStatsVO.StatItemVO item : categoryData) {
                    // 参数：Key, Member(分类名), Score(文章数)
                    redisUtils.zAdd(DASHBOARD_CATEGORY_KEY, item.getName(), item.getValue());
                }
                // 为该 ZSet 设置 10 分钟缓存过期时间（按你项目实际 TimeUnit 引入，这里假设是 TimeUnit.MINUTES）
                redisUtils.expire(DASHBOARD_CATEGORY_KEY, 10, TimeUnit.MINUTES);
            }
        }

        // ================== 核心实现结束 ==================
        // 4. 组装回大 VO 实体返给前端
        vo.setCategoryData(categoryData);


        // 5. 组装近七天图表趋势 (Trend Data)
// ================== 核心实现开始 ==================

// 1. 🔍 优先从 Redis 缓存中读取整个趋势大对象
        DashboardStatsVO.TrendVO trend = (DashboardStatsVO.TrendVO) redisUtils.get(DASHBOARD_TREND_KEY);

        // 2. 🎯 判断是否命中缓存：如果不为空，说明命中，直接跳过下面的数据库计算逻辑
        if (trend == null) {
            // 🗄️ 缓存未命中：执行完整的数据库查询与数据对齐
            trend = new DashboardStatsVO.TrendVO();

            // ② 用 Java 动态生成近 7 天的日期序列（从 6 天前到今天）
            List<String> dates = new ArrayList<>();
            DateTimeFormatter formatter = DateTimeFormatter.ofPattern("MM-dd"); // M-d 匹配 7-9，MM-dd 匹配 07-09
            LocalDate today = LocalDate.now();
            for (int i = 6; i >= 0; i--) {
                dates.add(today.minusDays(i).format(formatter));
            }
            trend.setDates(dates);

            // ③ 执行数据库查询
            List<Map<String, Object>> publishRaw = articleMapper.selectPublishTrend();
            List<Map<String, Object>> viewRaw = articleMapper.selectViewTrend();

            // ④ 将数据库的 List<Map> 转换为易于检索的 Map<日期, 数量> 结构
            Map<String, Integer> publishMap = publishRaw.stream()
                    .collect(Collectors.toMap(
                            m -> String.valueOf(m.get("date_str")),
                            m -> Integer.parseInt(String.valueOf(m.get("count_num"))),
                            (v1, v2) -> v1
                    ));

            Map<String, Integer> viewMap = viewRaw.stream()
                    .collect(Collectors.toMap(
                            m -> String.valueOf(m.get("date_str")),
                            m -> Integer.parseInt(String.valueOf(m.get("count_num"))),
                            (v1, v2) -> v1
                    ));

            // ⑤ 核心对齐：按照标准 7 天日期序列依次填充数据，断档的自动补 0
            List<Integer> publishCounts = new ArrayList<>();
            List<Integer> viewCounts = new ArrayList<>();

            for (String date : dates) {
                // 打印出来看看，Java 生成的 date 到底长啥样，而 publishMap 里的真实的 Key 又长啥样
                publishCounts.add(publishMap.getOrDefault(date, 0));
                viewCounts.add(viewMap.getOrDefault(date, 0));
            }

            trend.setPublishCounts(publishCounts);
            trend.setViewCounts(viewCounts);

            // ⑥ 💾 同步写入 Redis 缓存，设置 30 分钟过期
            redisUtils.set(DASHBOARD_TREND_KEY, trend, 30, TimeUnit.MINUTES);
        }

// 3. 🚀 无论从缓存拿到的，还是从数据库刚计算完的，最终都装填进总 VO 返回
        vo.setTrendData(trend);


        // ================== 核心实现结束 ==================

        return vo;
    }

    @Override
    public TodoSummaryVO getTodoSummary() {
        // 1. 待审核评论（status = 0）
        Long pendingComments = commentMapper.selectCount(
                new LambdaQueryWrapper<Comment>().eq(Comment::getStatus, 0));
        // 2. 待审核友链申请（status = 0）
        Long pendingLinks = friendLinkMapper.selectCount(
                new LambdaQueryWrapper<FriendLink>().eq(FriendLink::getStatus, 0));
        // 3. 草稿箱文章（status = 0 且未进入回收站）
        Long draftArticles = articleMapper.selectCount(
                new LambdaQueryWrapper<Article>()
                        .eq(Article::getStatus, 0)
                        .eq(Article::getIsDeleted, 0));
        // 4. 已隐藏留言（status = 1）
        Long hiddenMessages = messageMapper.selectCount(
                new LambdaQueryWrapper<Message>().eq(Message::getStatus, 1));

        long commentCount = pendingComments != null ? pendingComments : 0L;
        long linkCount = pendingLinks != null ? pendingLinks : 0L;
        long draftCount = draftArticles != null ? draftArticles : 0L;
        long hiddenMsgCount = hiddenMessages != null ? hiddenMessages : 0L;

        return TodoSummaryVO.builder()
                .total(commentCount + linkCount)
                .pendingComments(commentCount)
                .pendingLinks(linkCount)
                .draftArticles(draftCount)
                .hiddenMessages(hiddenMsgCount)
                .build();
    }
}