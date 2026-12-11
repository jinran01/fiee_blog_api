# Fiee's Blog API

基于 **Spring Boot 3.5 + Java 21** 构建的博客前台门户与后台管理系统统一后端接口服务，集成 **MySQL、Redis、RabbitMQ、Elasticsearch、WebSocket、阿里云 OSS / 七牛云 Kodo** 等中间件，提供完整的文章发布与全文检索、互动评论留言、实时聊天室、OSS 素材与孤儿清理、RBAC 动态鉴权及系统运行监控能力。

---

## 核心技术栈

| 维度 | 技术选型 | 说明 |
| :--- | :--- | :--- |
| 基础框架 | Spring Boot `3.5.8` / Java `21` | RESTful API、AOP、异步线程池、定时任务 |
| 数据持久层 | MySQL `8.x` + MyBatis-Plus `3.5.7` | 物理分页、多表联查、逻辑回收站 |
| 缓存与限流 | Redis + Lettuce (`commons-pool2`) | 路由权限缓存、Lua 原子限流、脏集合计数、分布式锁、OAuth `state` 托管 |
| 认证与鉴权 | Sa-Token `1.37.0` + `sa-token-redis-jackson` | Token 持久化、活跃超时续期、强制踢下线、RBAC 动态鉴权 |
| 消息队列 | RabbitMQ (`spring-boot-starter-amqp`) | 异步邮件通知、ES 索引同步、3 次退避重试 + 统一死信队列（DLQ） |
| 全文检索 | Elasticsearch (`spring-boot-starter-data-elasticsearch`) | IK 分词高亮检索、文章发布/删文/草稿/恢复全生命周期索引同步 |
| 实时通信 | Jakarta WebSocket (`@ServerEndpoint`) | 公共聊天室、Origin 防 CSWSH、Sa-Token 鉴权、游标分页历史消息 |
| 对象存储 | 阿里云 OSS SDK `3.17.4` / 七牛云 SDK `7.15.0` | 前端直传签名策略模式、MD5 秒传、存量同步、孤儿素材扫描清理 |
| 其他能力 | SpringDoc OpenAPI `2.8.5` / Thymeleaf / OSHI `6.4.0` / ip2region `2.6.6` / sensitive-word / ROME | Swagger 文档、HTML 邮件模板、服务器监控、IP 归属地、敏感词过滤、RSS 订阅 |

---

## 核心功能模块

### 1. 前台门户（免登录 / 游客可读）
* **文章浏览与搜索**：已发布文章分页检索、详情阅读（Redis 原子浏览量自增 + 脏集合增量落库）、上一篇/下一篇导航、Elasticsearch 关键词高亮检索。
* **分类 / 标签 / RSS**：分类统计列表、全量标签云（Redis 缓存）、`/feed` RSS 订阅源。
* **互动能力**：文章点赞与收藏（`tb_article_like` / `tb_article_star` 持久化 + Redis 加速）、一/二级评论分页（支持 `isAuthor` 作者标识防伪造）、全息留言板、友链申请与展示。
* **认证体系**：用户名/邮箱 + 密码登录、QQ / GitHub 第三方 OAuth 登录（`tb_user_oauth` 账号解耦 + 后端 Redis 托管一次性 `state`）、邮箱验证码绑定与换绑、第三方用户首次自定义用户名与密码。
* **公共聊天室**：WebSocket 实时弹幕/语音广播（未登录可只读旁听，登录后可发言），历史消息支持 `beforeId` 游标分页懒加载。

### 2. 后台管理（RBAC 动态鉴权）
* **内容管理**：文章发布/编辑/草稿、快捷发布与置顶、**文章回收站（软删除 / 一键恢复 / 不可逆彻底清除）**、分类管理、标签管理。
* **互动审核**：评论分页（支持按文章标题搜索、批量审核并通过后自动补发邮件、批量级联删除）、留言审核与删除、友链审核（状态变更自动发邮件通知）。
* **OSS 素材中心**：前端直传签名、32 位 MD5 秒传校验、上传登记、存量历史文件同步、**全库引用 + Markdown 正文插图孤儿素材扫描**、防误删校验与云端同步清理。
* **系统与 RBAC**：用户管理（在线状态实时检测、强制踢下线、重置密码、启用/禁用）、角色管理（聚合用户数、菜单与 API 权限树授权）、菜单管理、权限资源树管理（支持 `type` 区分目录与真实 API）、站点全局配置（开启维护模式自动维护 `maintenanceStartTime`）、操作审计日志。
* **仪表盘与监控**：首页多维度统计与 7 日趋势、顶部待办小铃铛（`GET /api/v1/sys/todo/summary`）、CPU/内存/JVM/磁盘实时监控（OSHI）。

---

## 项目目录结构

```text
blog/
├── docs/                                  # 接口对接文档（如 oauth-credentials-api.md）
├── src/main/java/com/fiee/blog/
│   ├── BlogApplication.java               # 启动类（开启 @EnableScheduling）
│   ├── common/
│   │   ├── annotation/                    # @AccessLimit 限流、@Log 操作审计注解
│   │   ├── aspect/                        # Lua 原子限流切面、脱敏+截断审计日志切面
│   │   ├── constant/                      # CommonConstants 全局 Redis Key 与状态常量
│   │   ├── es/                            # Elasticsearch ArticleDocument 映射模型
│   │   ├── event/ & listener/             # 友链变更异步事件监听
│   │   ├── result/                        # Result 统一响应封装
│   │   └── storage/                       # 对象存储配置与签名策略接口
│   ├── config/                            # Async/CORS/ES/MyBatisPlus/RabbitMQ/Redis/RestTemplate/SaToken/WS 配置
│   ├── consumer/                          # RabbitMQ 消费者（ES 同步、验证码/评论/友链邮件）
│   ├── cron/                              # 定时任务（文章浏览量脏集合增量落库 + 分布式锁）
│   ├── exception/                         # BusinessException 与 GlobalExceptionHandler
│   ├── Interceptor/                       # VisitInterceptor 访客地域统计拦截器
│   ├── modules/
│   │   ├── article/                       # 文章、分类、标签、评论、留言、前台门户模块
│   │   └── system/                        # 用户、角色、菜单、权限、OAuth、OSS、聊天室、监控、配置、日志、待办模块
│   └── utils/                             # RedisUtils、IpUtils、TransactionAfterCommitUtils、MailTemplateUtil
└── src/main/resources/
    ├── application.yaml                   # 主配置（切换 dev / pro）
    ├── application-dev.yaml               # 开发环境配置
    ├── application-pro.yaml               # 生产环境配置
    ├── mapper/                            # MyBatis XML 映射文件
    └── templates/                         # Thymeleaf HTML 邮件模板
```

---

## 架构与工程化亮点

1. **RBAC 路由缓存与精准匹配**：`RbacAuthCacheService` 将 `tb_permission(type=1)` 与启用角色的映射规则缓存至 Redis（变更写库后自动失效），在 Java 侧按「精确 Method > `*` → 静态精确 URI > 动态模板 → `AntPathMatcher.getPatternComparator` 最优特异性」匹配，彻底消除每请求全表查库与 SQL 正则缺陷。
2. **Redis 生产级实践**：
   * 限流采用 **Lua 脚本原子执行 `INCR + EXPIRE`**，消除永久封禁 Key 隐患；
   * 全面使用非阻塞 **`SCAN`** 替代 `KEYS *`；
   * 浏览量通过 **脏集合（`blog:article:metrics_dirty`）+ `SPOP` 增量落库 + Redis 分布式锁（Lua 原子释放）** 实现高并发持久化；
   * 异步任务通过 `AsyncConfig` 显式配置有界线程池（`blogAsyncExecutor`）与统一异常捕获。
3. **RabbitMQ 消息可靠性闭环**：
   * 所有业务队列统一绑定死信交换机 `blog.dlx.exchange` 与死信队列 `blog.dlq.queue`，消费者失败按退避策略重试 3 次后自动进入 DLQ；
   * 通过 `TransactionAfterCommitUtils.runAfterCommit` 确保 **MySQL 事务提交成功后再投递 MQ 或清理缓存**，杜绝幽灵消息与缓存脏回填。
4. **安全防护**：
   * 审计日志默认关闭响应体落库（`saveResponse = false`），对入参/响应/异常做 2000 字符截断与预编译正则脱敏；
   * 个人中心邮箱换绑独立为「发送验证码 + 校验更新」两步流程，禁止在基本资料接口绕过验证码篡改邮箱；
   * WebSocket 握手校验 Origin（防 CSWSH），每次发言实时校验 Sa-Token（过滤被踢 `ABNORMAL_LIST`）、限频防刷屏并自动续期活跃时间。

---

## 快速开始

### 1. 环境准备
* **JDK**：21+
* **Maven**：3.9+（或直接使用项目自带 `./mvnw` / `mvnw.cmd`）
* **中间件**：MySQL 8.0+、Redis 6+、RabbitMQ 3.x、Elasticsearch 8.x（需安装 `ik` 中文分词插件）

### 2. 配置修改
编辑 [application-dev.yaml](src/main/resources/application-dev.yaml) 或 [application-pro.yaml](src/main/resources/application-pro.yaml)，替换为你的环境连接信息：
* `spring.datasource`（MySQL）
* `spring.data.redis`（Redis）
* `spring.rabbitmq`（RabbitMQ）
* `spring.elasticsearch` & `spring.ssl.bundle`（ES 证书与账号）
* `spring.mail`（SMTP 授权码）
* `storage.type`（`aliyun` 或 `qiniu` 及对应 AK/SK）
* `oauth.github` / `oauth.qq`（OAuth Client ID & Secret）

### 3. 本地开发运行
```bash
# Windows
.\mvnw.cmd spring-boot:run

# Linux / macOS
./mvnw spring-boot:run
```
启动成功后默认监听 `8080` 端口，本地 API 文档地址：
* Swagger UI：`http://localhost:8080/swagger-ui.html`
* OpenAPI JSON：`http://localhost:8080/v3/api-docs`

### 4. 生产打包与部署
```bash
# 跳过测试打包可执行 JAR
./mvnw clean package -DskipTests

# 启动生产环境（建议加 -Djava.net.preferIPv4Stack=true，避免无公网 IPv6 环境下访问 QQ OAuth / QQ SMTP 超时）
java -Djava.net.preferIPv4Stack=true -jar target/blog-0.0.1-SNAPSHOT.jar --spring.profiles.active=pro
```

---

## 核心 API 入口速览

| 模块 | 路径前缀 | 代表接口 |
| :--- | :--- | :--- |
| 认证与 OAuth | `/api/v1/sys`、`/api/v1/public/auth` | `POST /sys/login`、`POST /sys/register`、`GET /public/auth/state`、`POST /public/auth/{qq\|github}` |
| 前台门户 | `/api/v1/public`、`/feed` | `GET /public/article/page`、`GET /public/article/detail/{id}`、`GET /public/search/article`、`GET /public/config/all` |
| 后台文章 & 回收站 | `/api/v1/article` | `POST /publish`、`DELETE /delete/{id}`、`PUT /restore/{id}`、`DELETE /purge/{id}`、`PUT /{id}/status/{status}` |
| 评论与留言 | `/api/v1/comment`、`/api/v1/message` | `POST /auth/comment/launch`、`PUT /comment/audit`、`DELETE /comment/delete`、`POST /message/status` |
| 个人中心 | `/api/v1/sys/user/profile` | `GET /profile`、`POST /profile/update`、`POST /profile/email/code`、`POST /profile/email`、`POST /profile/credentials` |
| OSS 素材中心 | `/api/v1/sys/oss` | `GET /signature`、`GET /check`、`POST /record`、`GET /page`、`DELETE /delete`、`POST /sync`、`GET /orphans` |
| 公共聊天室 | `/api/v1/chat` | `WS /api/v1/chat?token=...`、`GET /api/v1/chat/history?beforeId=&size=20` |
| 仪表盘 / 待办 / 监控 | `/api/v1/sys` | `GET /sys/dashboard/statistics`、`GET /sys/todo/summary`、`GET /sys/monitor/data` |

---

## 生产部署注意事项

1. **敏感密钥管理**：切勿将真实生产环境的数据库密码、OSS AK/SK、OAuth Secret、邮箱授权码提交到公开代码仓库，生产部署建议使用环境变量覆盖或配置中心注入，并关闭 `springdoc` 文档入口。
2. **RabbitMQ 死信队列升级**：若从旧版本无 DLX 队列升级，首次启动前需先删除旧业务队列，由 Spring Boot 重启后自动按带 `x-dead-letter-exchange` 参数重建。
3. **权限配置**：新增后台接口需在 `tb_permission` 表录入（`type = 1` 表示真实 API，`type = 0` 表示目录分组）并分配给对应角色；未配置的非白名单路由默认仅 `admin` 角色可访问。
