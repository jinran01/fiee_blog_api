package com.fiee.blog.modules.article.service.impl;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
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
import com.github.houbb.sensitive.word.core.SensitiveWordHelper;
import org.apache.commons.lang3.StringUtils;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
* @author FIEE
* @description 针对表【tb_comment(文章评论及多级回复管理表)】的数据库操作Service实现
* @createDate 2026-06-20 20:08:28
*/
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

        List<CommentVO> voList = rootCommentPage.getRecords().stream().map(root -> {
            CommentVO rootVO = convertToVO(root);

            // 💡 动态解算：实时查出当前主评论名下总共挂载了多少条子代回复，以便前台按需初始化回复分页器
            Long replyCount = this.count(new LambdaQueryWrapper<Comment>().eq(Comment::getParentId, root.getId()));
            rootVO.setTotalRepliesCount(replyCount != null ? replyCount.intValue() : 0);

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

        List<CommentVO> voList = replyPage.getRecords().stream()
                .map(this::convertToVO)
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
     * 辅助格式化工具：Entity -> VO
     */
    private CommentVO convertToVO(Comment comment) {
        CommentVO vo = new CommentVO();
        BeanUtils.copyProperties(comment, vo);
        vo.setTime(comment.getCreateTime().toString().replace("T", " ").substring(0, 16));
        vo.setNickname(comment.getNickname()); // 咬合前台字段名.vue]
        return vo;
    }

    private void triggerCommentEmailNotice(Comment comment, Comment targetComment) {
        //上线更新
        String articleUrl = "https://www.aifiee.cn/article/" + comment.getArticleId();
//        String articleUrl = "http://localhost:3000/article/" + comment.getArticleId();
        CommentEmailMsgDTO mailDto = new CommentEmailMsgDTO();
        mailDto.setArticleUrl(articleUrl);
        mailDto.setActiveAuthor(comment.getNickname() + "：");
        mailDto.setActiveContent(comment.getContent());

        // 🎯 站长/系统管理员邮箱，用来做最后的兜底
        final String SYSTEM_ADMIN_EMAIL = "260043270@qq.com";

        // ==========================================
        // 场景 A：一级新评论 -> 通知【这篇文章的作者】
        // ==========================================
        if (comment.getParentId() == 0) {
            // 1. 查出当前文章
            Article article = articleService.getById(comment.getArticleId());
            String authorEmail = SYSTEM_ADMIN_EMAIL; // 默认给站长
            String authorNickname = "博主";

            if (article != null) {
                // 2. 查出文章作者
                User articleAuthor = userService.getById(article.getCreator());
                if (articleAuthor != null && articleAuthor.getEmail() != null && !articleAuthor.getEmail().isEmpty()) {
                    authorEmail = articleAuthor.getEmail(); // 🎯 找到了真正的文章作者邮箱
                    authorNickname = articleAuthor.getNickname();
                }
            }

            mailDto.setToEmail(authorEmail);
            mailDto.setSubject("🔔 您的文章有了新的留言！");
            mailDto.setTitle("🔔 您的文章有了新的留言！");
            mailDto.setGreeting(String.format("尊敬的 %s：", authorNickname));
            mailDto.setIntro(String.format("用户 [%s] 在您的文章发表了新评论：", comment.getNickname()));

            rabbitTemplate.convertAndSend(RabbitMqConfig.MAIL_EXCHANGE, RabbitMqConfig.COMMENT_MAIL_ROUTING_KEY, mailDto);
        }
        // ==========================================
        // 场景 B：二级/多级回复 -> 通知【被回复的那个读者或作者】
        // ==========================================
        else {
            if (targetComment != null) {
                // 直接定位是谁被回复了
                User replyUser = userService.getById(targetComment.getUserId());

                String targetEmail = null;
                if (replyUser != null && replyUser.getEmail() != null && !replyUser.getEmail().isEmpty()) {
                    targetEmail = replyUser.getEmail();
                } else {
                    // 如果被回复的人没写邮箱，且被回复的人刚好是文章原作者，则转投站长邮箱处理
                    targetEmail = SYSTEM_ADMIN_EMAIL;
                }

                if (targetEmail != null) {
                    mailDto.setToEmail(targetEmail);
                    mailDto.setSubject("💬 您在博客的评论收到了新回复！");
                    mailDto.setTitle("💬 您在博客的评论收收到了新回复！");
                    mailDto.setGreeting("Hi " + targetComment.getNickname() + "：");
                    mailDto.setIntro("您之前发表的评论收到了来自 [" + comment.getNickname() + "] 的新回复：");
                    mailDto.setParentAuthor("您的原评论：");
                    mailDto.setParentContent(targetComment.getContent());

                    rabbitTemplate.convertAndSend(RabbitMqConfig.MAIL_EXCHANGE, RabbitMqConfig.COMMENT_MAIL_ROUTING_KEY, mailDto);
                }
            }
        }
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
        if (StringUtils.isNotBlank(queryParam.getNickname())) {
            wrapper.like(Comment::getNickname, queryParam.getNickname());
        }

        // 排序规则：待审核(0)排前面，其次按发表时间倒序
        wrapper.orderByAsc(Comment::getStatus)
                .orderByDesc(Comment::getCreateTime);

        return baseMapper.selectPage(page, wrapper);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean auditComment(CommentAuditDTO auditDTO) {
        // 快捷更新状态
        Comment comment = new Comment();
        comment.setId(auditDTO.getId());
        comment.setStatus(auditDTO.getStatus());
        return baseMapper.updateById(comment) > 0;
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



}




