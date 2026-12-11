package com.fiee.blog.modules.article.service.impl;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.fiee.blog.config.RabbitMqConfig;
import com.fiee.blog.exception.BusinessException;
import com.fiee.blog.modules.article.entity.Article;
import com.fiee.blog.modules.article.entity.Comment;
import com.fiee.blog.modules.article.model.dto.CommentAuditDTO;
import com.fiee.blog.modules.article.model.dto.CommentEmailMsgDTO;
import com.fiee.blog.modules.article.model.dto.CommentSaveDTO;
import com.fiee.blog.modules.article.model.vo.CommentVO;
import com.fiee.blog.modules.article.param.CommentPageQueryParam;
import com.fiee.blog.modules.article.param.CommentQueryParam;
import com.fiee.blog.modules.article.param.ReplyPageQueryParam;
import com.fiee.blog.modules.article.service.ArticleService;
import com.fiee.blog.modules.article.service.CommentService;
import com.fiee.blog.modules.article.mapper.CommentMapper;
import com.fiee.blog.modules.system.entity.SysConfig;
import com.fiee.blog.modules.system.entity.User;
import com.fiee.blog.modules.system.service.SysConfigService;
import com.fiee.blog.modules.system.service.UserService;
import com.fiee.blog.utils.TransactionAfterCommitUtils;
import lombok.extern.slf4j.Slf4j;
import com.github.houbb.sensitive.word.core.SensitiveWordHelper;
import org.apache.commons.lang3.StringUtils;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
* @author FIEE
* @description 针对表【tb_comment(文章评论及多级回复管理表)】的数据库操作Service实现
* @createDate 2026-06-20 20:08:28
*/
@Slf4j
@Service
public class CommentServiceImpl extends ServiceImpl<CommentMapper, Comment>
    implements CommentService{
    @Autowired
    private RabbitTemplate rabbitTemplate;
    private final UserService userService;
    private final SysConfigService sysConfigService;
    @Autowired
    private ArticleService articleService;
    public CommentServiceImpl(UserService userService, SysConfigService sysConfigService) {
        this.userService = userService;
        this.sysConfigService = sysConfigService;
    }

    /**
     * 📡 1. 完美契合要求格式：【主评论】流式物理分页拉取
     */
    @Override
    public IPage<CommentVO> obtainRootCommentPage(CommentPageQueryParam queryParam) {
        // 1. 利用 BasePageParam 内置的方法优雅构建分页参数大礼包
        Page<Comment> page = queryParam.buildPage();

        // 2. 组装查询 wrapper 线槽（仅拉取 parent_id = 0 的顶级楼主弹幕信号）
        LambdaQueryWrapper<Comment> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(Comment::getArticleId, queryParam.getArticleId())
                .eq(Comment::getParentId, 0L).eq(Comment::getStatus,1);
        wrapper.orderByDesc(Comment::getCreateTime); // 最新发表的主评论排在最前面

        // 3. 执行 MyBatis-Plus 物理分页
        IPage<Comment> rootCommentPage = this.page(page, wrapper);

        // 4. 重组映射为携带 repliesCount（回复总数）的真正前台 VO 分页大礼包
        IPage<CommentVO> resultPage = new Page<>();
        BeanUtils.copyProperties(rootCommentPage, resultPage);

        // 批量统计本页主评论下已审核通过(status = 1)的子回复数，1 条 GROUP BY SQL 替代 N+1 循环查库
        List<Comment> rootRecords = rootCommentPage.getRecords();
        Map<Long, Integer> replyCountMap = Collections.emptyMap();
        if (rootRecords != null && !rootRecords.isEmpty()) {
            List<Long> rootIds = rootRecords.stream().map(Comment::getId).collect(Collectors.toList());
            List<Map<String, Object>> countRows = baseMapper.countApprovedRepliesByParentIds(rootIds);
            replyCountMap = new HashMap<>(countRows.size());
            for (Map<String, Object> row : countRows) {
                Object pidObj = row.get("parentId");
                Object cntObj = row.get("replyCount");
                if (pidObj instanceof Number pidNum && cntObj instanceof Number cntNum) {
                    replyCountMap.put(pidNum.longValue(), cntNum.intValue());
                }
            }
        }

        final Long articleCreatorId = resolveArticleCreatorId(queryParam.getArticleId());
        final Map<Long, Integer> finalReplyCountMap = replyCountMap;
        List<CommentVO> voList = rootRecords.stream().map(root -> {
            CommentVO rootVO = convertToVO(root, articleCreatorId);
            rootVO.setTotalRepliesCount(finalReplyCountMap.getOrDefault(root.getId(), 0));
            return rootVO;
        }).collect(Collectors.toList());

        resultPage.setRecords(voList);
        return resultPage;
    }

    /**
     * 📡 2. 完美契合要求格式：【局部二级回复流】独立物理分页拉取
     */
    @Override
    public IPage<CommentVO> obtainReplyPage(ReplyPageQueryParam queryParam) {
        // 1. 构建二级局部紧凑型物理页码参数
        Page<Comment> page = queryParam.buildPage();

        // 2. 组装查询 wrapper 线槽（精准捕获 parent_id 指向该大卡片的子流）
        LambdaQueryWrapper<Comment> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(Comment::getParentId, queryParam.getParentId()).eq(Comment::getStatus,1);
        wrapper.orderByAsc(Comment::getCreateTime); // 回复按时间线正序平移滚动，确保对话可读

        // 3. 执行 MyBatis-Plus 物理分页
        IPage<Comment> replyPage = this.page(page, wrapper);

        // 4. 类型擦除重组转化
        IPage<CommentVO> resultPage = new Page<>();
        BeanUtils.copyProperties(replyPage, resultPage);

        List<Comment> replyRecords = replyPage.getRecords();
        Long articleId = (replyRecords != null && !replyRecords.isEmpty()) ? replyRecords.get(0).getArticleId() : null;
        final Long articleCreatorId = resolveArticleCreatorId(articleId);

        List<CommentVO> voList = replyRecords.stream()
                .map(reply -> convertToVO(reply, articleCreatorId))
                .collect(Collectors.toList());

        resultPage.setRecords(voList);
        return resultPage;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean saveCommentOrReply(CommentSaveDTO dto) {
        long userId;
        if (StpUtil.isLogin()){
            Object loginId = StpUtil.getLoginId();
            userId = Long.parseLong(String.valueOf(loginId));
        }else {
            throw new BusinessException(401,"用户信息不存在，请重新登录");
        }
        User user = userService.getById(userId);
        Comment comment = new Comment();
        comment.setArticleId(dto.getArticleId());
        comment.setUserId(userId);
        comment.setNickname(user.getNickname());
        comment.setAvatar(user.getAvatar());
        String cleanContent = SensitiveWordHelper.replace(dto.getContent().trim());
        comment.setContent(cleanContent);
        SysConfig isAuditComment = sysConfigService.getOne(new LambdaQueryWrapper<SysConfig>().eq(SysConfig::getConfigKey, "isAuditComment"));
        comment.setStatus("1".equals(isAuditComment.getConfigValue())?0:1);

        // 判定是主评论还是子代回复
        Comment targetComment = null; // 留作后续发送邮件时使用
        if (dto.getParentId() == null || dto.getParentId() == 0) {
            // A. 一级主评论
            comment.setParentId(0L);
        } else {
            // B. 二级/多级级联回复：parent_id 始终指向所属的一级主评论 ID
            comment.setParentId(dto.getParentId());

            // 自动嗅探被回复人的属性节点
            if (dto.getReplyCommentId() != null) {
                targetComment = this.getById(dto.getReplyCommentId());
                if (targetComment != null) {
                    comment.setReplyUserId(targetComment.getUserId());
                    comment.setReplyNickname(targetComment.getNickname());
                }
            }
        }
        // 1. 执行入库
        boolean isSaved = this.save(comment);
        // 2. 入库成功且不需要审核时，投递到 MQ
        if (isSaved && comment.getStatus() == 1) {
            triggerCommentEmailNotice(comment, targetComment);
        }
        return isSaved;
    }

    /**
     * 辅助格式化工具：Entity -> VO（附带是否文章作者标识）
     */
    private CommentVO convertToVO(Comment comment, Long articleCreatorId) {
        CommentVO vo = new CommentVO();
        BeanUtils.copyProperties(comment, vo);
        vo.setTime(comment.getCreateTime().toString().replace("T", " ").substring(0, 16));
        vo.setNickname(comment.getNickname()); // 咬合前台字段名.vue]
        vo.setIsAuthor(articleCreatorId != null && Objects.equals(comment.getUserId(), articleCreatorId));
        return vo;
    }

    /**
     * 仅查询文章创建者 ID（单列主键查询，零 N+1）
     */
    private Long resolveArticleCreatorId(Long articleId) {
        if (articleId == null) {
            return null;
        }
        Article article = articleService.getOne(new LambdaQueryWrapper<Article>()
                .select(Article::getCreator)
                .eq(Article::getId, articleId)
                .last("LIMIT 1"));
        return article != null ? article.getCreator() : null;
    }

    private void triggerCommentEmailNotice(Comment comment, Comment targetComment) {
        String articleUrl = "https://www.aifiee.cn/article/" + comment.getArticleId();
        CommentEmailMsgDTO mailDto = new CommentEmailMsgDTO();
        mailDto.setArticleUrl(articleUrl);
        mailDto.setActiveAuthor(comment.getNickname() + "：");
        mailDto.setActiveContent(comment.getContent());

        // 站长/系统管理员邮箱，用于文章作者未填邮箱时的兜底通知
        final String SYSTEM_ADMIN_EMAIL = "260043270@qq.com";
        Article article = articleService.getById(comment.getArticleId());

        // ==========================================
        // 场景 A：一级新评论 -> 通知【这篇文章的作者】
        // ==========================================
        if (comment.getParentId() == null || comment.getParentId() == 0L) {
            // 自己评论自己的文章不发送邮件提醒
            if (article != null && Objects.equals(comment.getUserId(), article.getCreator())) {
                return;
            }

            String authorEmail = SYSTEM_ADMIN_EMAIL;
            String authorNickname = "博主";
            if (article != null) {
                User articleAuthor = userService.getById(article.getCreator());
                if (articleAuthor != null && StringUtils.isNotBlank(articleAuthor.getEmail())) {
                    authorEmail = articleAuthor.getEmail();
                    authorNickname = articleAuthor.getNickname();
                }
            }

            mailDto.setToEmail(authorEmail);
            mailDto.setSubject("🔔 您的文章有了新的留言！");
            mailDto.setTitle("🔔 您的文章有了新的留言！");
            mailDto.setGreeting(String.format("尊敬的 %s：", authorNickname));
            mailDto.setIntro(String.format("用户 [%s] 在您的文章发表了新评论：", comment.getNickname()));

            sendCommentEmailAfterCommit(mailDto, "评论");
            return;
        }

        // ==========================================
        // 场景 B：二级/多级回复 -> 通知【被回复的读者或作者】
        // ==========================================
        Comment parentComment = (targetComment == null) ? this.getById(comment.getParentId()) : null;
        Long targetUserId = targetComment != null
                ? targetComment.getUserId()
                : (comment.getReplyUserId() != null ? comment.getReplyUserId()
                : (parentComment != null ? parentComment.getUserId() : null));
        String targetNickname = targetComment != null
                ? targetComment.getNickname()
                : (StringUtils.isNotBlank(comment.getReplyNickname()) ? comment.getReplyNickname()
                : (parentComment != null ? parentComment.getNickname() : "用户"));
        String targetContent = targetComment != null
                ? targetComment.getContent()
                : (parentComment != null ? parentComment.getContent() : "");

        // 自己回复自己或找不到被回复人时不发送邮件
        if (targetUserId == null || Objects.equals(comment.getUserId(), targetUserId)) {
            return;
        }

        User replyUser = userService.getById(targetUserId);
        String targetEmail = null;
        if (replyUser != null && StringUtils.isNotBlank(replyUser.getEmail())) {
            targetEmail = replyUser.getEmail();
        } else if (article != null && Objects.equals(targetUserId, article.getCreator())) {
            // 仅当被回复人是文章原作者且未填写邮箱时，才兜底转投站长邮箱；普通读者没填邮箱则跳过
            targetEmail = SYSTEM_ADMIN_EMAIL;
        }

        if (StringUtils.isBlank(targetEmail)) {
            return;
        }

        mailDto.setToEmail(targetEmail);
        mailDto.setSubject("💬 您在博客的评论收到了新回复！");
        mailDto.setTitle("💬 您在博客的评论收到了新回复！");
        mailDto.setGreeting("Hi " + targetNickname + "：");
        mailDto.setIntro("您之前发表的评论收到了来自 [" + comment.getNickname() + "] 的新回复：");
        mailDto.setParentAuthor("您的原评论：");
        mailDto.setParentContent(targetContent);

        sendCommentEmailAfterCommit(mailDto, "回复");
    }

    /**
     * 在数据库事务提交后再投递评论/回复通知邮件，避免事务回滚仍发出幽灵邮件
     */
    private void sendCommentEmailAfterCommit(CommentEmailMsgDTO mailDto, String scene) {
        TransactionAfterCommitUtils.runAfterCommit(() -> {
            try {
                rabbitTemplate.convertAndSend(RabbitMqConfig.MAIL_EXCHANGE, RabbitMqConfig.COMMENT_MAIL_ROUTING_KEY, mailDto);
            } catch (Exception mqErr) {
                log.error("❌ [评论服务] 事务提交后投递{}邮件消息失败，收件人: {}", scene, mailDto.getToEmail(), mqErr);
            }
        });
    }
    @Override
    public IPage<Comment> getCommentPage(CommentQueryParam queryParam) {
        // 1. 利用 BasePageParam 分页插件快速构建
        Page<Comment> page = queryParam.buildPage();

        // 2. 构建动态查询条件
        LambdaQueryWrapper<Comment> wrapper = new LambdaQueryWrapper<>();

        if (queryParam.getStatus() != null) {
            wrapper.eq(Comment::getStatus, queryParam.getStatus());
        }
        if (queryParam.getArticleId() != null) {
            wrapper.eq(Comment::getArticleId, queryParam.getArticleId());
        }
        if (StringUtils.isNotBlank(queryParam.getArticleTitle())) {
            List<Article> matchedArticles = articleService.list(new LambdaQueryWrapper<Article>()
                    .select(Article::getId)
                    .eq(Article::getIsDeleted, 0)
                    .like(Article::getTitle, queryParam.getArticleTitle().trim()));
            if (matchedArticles == null || matchedArticles.isEmpty()) {
                return page;
            }
            List<Long> matchedIds = matchedArticles.stream().map(Article::getId).collect(Collectors.toList());
            wrapper.in(Comment::getArticleId, matchedIds);
        }
        if (StringUtils.isNotBlank(queryParam.getNickname())) {
            wrapper.like(Comment::getNickname, queryParam.getNickname());
        }

        // 排序规则：待审核(0)排前面，其次按发表时间倒序
        wrapper.orderByAsc(Comment::getStatus)
                .orderByDesc(Comment::getCreateTime);

        IPage<Comment> resultPage = baseMapper.selectPage(page, wrapper);

        // 3. 批量回填 articleTitle（1 条 IN 查询避免 N+1；已物理/逻辑删除的文章保持 null 由前端降级展示）
        List<Comment> records = resultPage.getRecords();
        if (records != null && !records.isEmpty()) {
            List<Long> articleIds = records.stream()
                    .map(Comment::getArticleId)
                    .filter(Objects::nonNull)
                    .distinct()
                    .collect(Collectors.toList());
            if (!articleIds.isEmpty()) {
                List<Article> articles = articleService.list(new LambdaQueryWrapper<Article>()
                        .select(Article::getId, Article::getTitle)
                        .eq(Article::getIsDeleted, 0)
                        .in(Article::getId, articleIds));
                Map<Long, String> titleMap = new HashMap<>();
                if (articles != null) {
                    for (Article article : articles) {
                        titleMap.put(article.getId(), article.getTitle());
                    }
                }
                for (Comment record : records) {
                    if (record.getArticleId() != null) {
                        record.setArticleTitle(titleMap.get(record.getArticleId()));
                    }
                }
            }
        }
        return resultPage;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean auditComment(CommentAuditDTO auditDTO) {
        if (auditDTO == null || (!Objects.equals(auditDTO.getStatus(), 1) && !Objects.equals(auditDTO.getStatus(), 2))) {
            throw new BusinessException(400, "非法审核状态：仅支持 1(通过) 或 2(拒绝)");
        }

        List<Long> targetIds = new ArrayList<>();
        if (auditDTO.getId() != null) {
            targetIds.add(auditDTO.getId());
        }
        if (auditDTO.getIds() != null && !auditDTO.getIds().isEmpty()) {
            auditDTO.getIds().stream()
                    .filter(Objects::nonNull)
                    .forEach(targetIds::add);
        }
        targetIds = targetIds.stream().distinct().collect(Collectors.toList());
        if (targetIds.isEmpty()) {
            throw new BusinessException(400, "请选择要审核的评论");
        }

        List<Comment> existingList = this.listByIds(targetIds);
        if (existingList == null || existingList.isEmpty()) {
            return false;
        }

        List<Long> existIds = existingList.stream().map(Comment::getId).collect(Collectors.toList());
        boolean updated = this.update(new LambdaUpdateWrapper<Comment>()
                .in(Comment::getId, existIds)
                .set(Comment::getStatus, auditDTO.getStatus()));

        // 仅当评论从非通过状态变更为“通过(1)”时，补发邮件提醒（事务提交后投递 MQ）
        if (updated && Objects.equals(auditDTO.getStatus(), 1)) {
            for (Comment existing : existingList) {
                if (!Objects.equals(existing.getStatus(), 1)) {
                    existing.setStatus(1);
                    triggerCommentEmailNotice(existing, null);
                }
            }
        }
        return updated;
    }

    /**
     * 🎯 级联安全删除
     * 如果删除了某条根评论，必须将其延伸出来的所有子回复一并斩断，防止产生脏数据
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean deleteCommentWithChildren(Long id) {
        // 1. 先斩草：删除所有 parent_id 指向当前 ID 的子回复
        baseMapper.delete(new LambdaQueryWrapper<Comment>().eq(Comment::getParentId, id));

        // 2. 后除根：删除当前评论本身
        return baseMapper.deleteById(id) > 0;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean deleteCommentsBatch(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            throw new BusinessException(400, "请选择需要删除的评论");
        }
        List<Long> distinctIds = ids.stream()
                .filter(id -> id != null && id > 0)
                .distinct()
                .collect(Collectors.toList());
        if (distinctIds.isEmpty()) {
            throw new BusinessException(400, "请选择需要删除的评论");
        }
        if (distinctIds.size() > 100) {
            throw new BusinessException(400, "单次批量删除评论不能超过 100 条");
        }

        // 一并级联删除所选评论及其下属所有子回复，避免产生孤儿回复
        baseMapper.delete(new LambdaQueryWrapper<Comment>()
                .in(Comment::getId, distinctIds)
                .or()
                .in(Comment::getParentId, distinctIds));
        return true;
    }



}




