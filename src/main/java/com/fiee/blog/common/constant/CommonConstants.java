package com.fiee.blog.common.constant;

/**
 * 系统全局统一常量类
 * 采用内部静态类组织不同维度的常量，避免常量类过度膨胀，提高代码可读性与可维护性。
 */
public class CommonConstants {

    /**
     * 🎯 Redis 缓存 Key 前缀及命名空间常量
     */
    public static class Redis {
        /**
         * 登录 Token 缓存前缀
         */
        public static final String LOGIN_TOKEN_PREFIX = "blog:login:token:";

        /**
         * 用户基本信息缓存前缀
         */
        public static final String USER_INFO_PREFIX = "blog:user:info:";

        /**
         * 验证码缓存前缀（通常设置5分钟过期）
         */
        public static final String CAPTCHA_CODE_PREFIX = "blog:captcha:code:";

        /**
         * 文章点击/阅读量原子自增 Key
         */
        public static final String ARTICLE_VIEW_COUNT_PREFIX = "blog:article:views:";

        /**
         * 文章点赞数原子自增 Key
         */
        public static final String ARTICLE_LIKE_COUNT_PREFIX = "blog:article:likes:";

        /**
         * 全台系统站点参数配置缓存 Key
         */
        public static final String SYSTEM_CONFIG_KEY = "blog:sys:config";

        /**
         * 动态导航菜单树缓存 Key 前缀
         */
        public static final String MENU_TREE_KEY_PREFIX = "blog:sys:menu_tree:";
        /**
         * 全量菜单数据
         */
        public static final String ALL_MENU = "blog:sys:all_menu:";
        /**
         * 动全量权限数据
         */
        public static final String ALL_PERMISSION = "blog:sys:all_permission:";

        /**
         * RBAC 接口路由权限规则缓存 Key
         */
        public static final String API_ROLE_RULES_KEY = "blog:auth:api_role_rules";

        /**
         * RBAC 用户角色标识缓存前缀 (后接 userId)
         */
        public static final String USER_ROLES_PREFIX = "blog:auth:user_roles:";

        /**
         * 前台全量分类列表缓存 Key (极速响应博客首页)
         */
        public static final String CATEGORY_LIST_KEY = "blog:portal:category_list";

        /**
         * 前台文章浏览量
         */
        public static final String KEY_VIEWS = "blog:article:views:";
        /**
         * 前台文章点赞用户
         */
        public static final String KEY_USER_LIKE = "blog:article:user_like:";
        /**
         * 前台文章收藏用户
         */
        public static final String KEY_USER_STAR = "blog:article:user_star:";

        /**
         * 文章互动指标脏集合 Key（Redis Set，仅记录发生过阅读/点赞/收藏变更的 articleId，供定时任务增量落库）
         */
        public static final String ARTICLE_METRICS_DIRTY_KEY = "blog:article:metrics_dirty";

        /**
         * 文章指标定时落库任务的分布式锁 Key（防止集群多实例重复刷库）
         */
        public static final String METRICS_SYNC_LOCK_KEY = "blog:lock:metrics_sync";

        /**
         * 前台全量标签列表缓存 Key (极速响应博客首页)
         */
        public static final String TAG_LIST_KEY = "blog:portal:tag_list:v2";

        /**
         * 控制台首页大屏缓存数据 Key
         */
        public static final String DASHBOARD_STATS_KEY = "blog:sys:dashboard_stats";
        /**
         * 统计每个区域的pv量
         */
        public static final String DASHBOARD_PV_KEY = "blog:dashboard_pv";
        /**
         * 网站总pv量
         */
        public static final String TOTAL_PV_KEY = "blog:total_pv";
        /**
         * 分类占比
         */
        public static final String DASHBOARD_CATEGORY_KEY = "blog:dashboard:category_stats";
        /**
         * 文章发布趋势和网站访问趋势
         */
        public static final String DASHBOARD_TREND_KEY = "blog:dashboard:trend";

        public static final String RSS_CACHE_KEY = "blog:rss:cache";

        /**
         * 第三方 OAuth 登录一次性防 CSRF state 缓存前缀（后接 state，TTL 5 分钟）
         */
        public static final String OAUTH_STATE_PREFIX = "blog:oauth:state:";
    }

    /**
     * 🎯 系统业务状态常量
     */
    public static class Status {
        /**
         * 启用 / 显示 / 正常 状态
         */
        public static final int ENABLE = 1;

        /**
         * 禁用 / 隐藏 / 封禁 状态
         */
        public static final int DISABLE = 0;

        /**
         * 文章状态：草稿
         */
        public static final int ARTICLE_DRAFT = 0;

        /**
         * 文章状态：已发布
         */
        public static final int ARTICLE_PUBLISHED = 1;

        /**
         * 审计日志状态：操作成功
         */
        public static final int LOG_SUCCESS = 1;

        /**
         * 审计日志状态：操作失败
         */
        public static final int LOG_FAILURE = 0;
    }

    /**
     * 🎯 系统级基础底座常量
     */
    public static class System {
        /**
         * 统一字符集编码
         */
        public static final String UTF8 = "UTF-8";

        /**
         * 日志审计默认匿名用户标识
         */
        public static final String ANONYMOUS_USER = "未登录游客";

        /**
         * 内置超级管理员账号
         */
        public static final String ADMIN_USERNAME = "admin";

        /**
         * 系统默认缺省头像图片 URL
         */
        public static final String DEFAULT_AVATAR = "https://cube.elemecdn.com/3/7c/3ea6beec64369c2642b92c6726f1epng.png";
    }
}
