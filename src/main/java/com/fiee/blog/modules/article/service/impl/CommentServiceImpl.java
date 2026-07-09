package com.fiee.blog.modules.article.service.impl;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.fiee.blog.modules.article.entity.Comment;
import com.fiee.blog.modules.article.model.dto.CommentAuditDTO;
import com.fiee.blog.modules.article.model.dto.CommentSaveDTO;
import com.fiee.blog.modules.article.model.vo.CommentVO;
import com.fiee.blog.modules.article.param.CommentPageQueryParam;
import com.fiee.blog.modules.article.param.CommentQueryParam;
import com.fiee.blog.modules.article.param.ReplyPageQueryParam;
import com.fiee.blog.modules.article.service.CommentService;
import com.fiee.blog.modules.article.mapper.CommentMapper;
import com.fiee.blog.modules.system.entity.SysConfig;
import com.fiee.blog.modules.system.entity.User;
import com.fiee.blog.modules.system.service.SysConfigService;
import com.fiee.blog.modules.system.service.UserService;
import com.github.houbb.sensitive.word.core.SensitiveWordHelper;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.BeanUtils;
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

    private final UserService userService;
    private final SysConfigService sysConfigService;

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
        long userId = 0L;
        if (StpUtil.isLogin()){
            Object loginId = StpUtil.getLoginId();
            userId = Long.parseLong(String.valueOf(loginId));
        }
        User user = userService.getById(userId);
        Comment comment = new Comment();
        comment.setArticleId(dto.getArticleId());
        comment.setUserId(userId);
        comment.setUsername(user.getUsername());
        comment.setAvatar(user.getAvatar());
        String cleanContent = SensitiveWordHelper.replace(dto.getContent().trim());
        comment.setContent(cleanContent);
        SysConfig isAuditComment = sysConfigService.getOne(new LambdaQueryWrapper<SysConfig>().eq(SysConfig::getConfigKey, "isAuditComment"));
        comment.setStatus("1".equals(isAuditComment.getConfigValue())?0:1);
        // 判定是主评论还是子代回复.vue]
        if (dto.getParentId() == null || dto.getParentId() == 0) {
            // A. 一级主评论
            comment.setParentId(0L);
        } else {
            // B. 二级/多级级联回复：parent_id 始终指向所属的一级主评论 ID
            comment.setParentId(dto.getParentId());

            // 自动嗅探被回复人的属性节点
            if (dto.getReplyCommentId() != null) {
                Comment targetComment = this.getById(dto.getReplyCommentId());
                if (targetComment != null) {
                    comment.setReplyUserId(targetComment.getUserId());
                    comment.setReplyUsername(targetComment.getUsername());
                }
            }
        }

        return this.save(comment);
    }

    /**
     * 辅助格式化工具：Entity -> VO
     */
    private CommentVO convertToVO(Comment comment) {
        CommentVO vo = new CommentVO();
        BeanUtils.copyProperties(comment, vo);
        vo.setTime(comment.getCreateTime().toString().replace("T", " ").substring(0, 16));
        vo.setAuthor(comment.getUsername()); // 咬合前台字段名.vue]
        return vo;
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
        if (StringUtils.isNotBlank(queryParam.getUsername())) {
            wrapper.like(Comment::getUsername, queryParam.getUsername());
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




