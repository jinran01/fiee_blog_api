package com.fiee.blog.modules.article.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fiee.blog.modules.article.entity.Comment;
import com.baomidou.mybatisplus.extension.service.IService;
import com.fiee.blog.modules.article.model.dto.CommentAuditDTO;
import com.fiee.blog.modules.article.model.dto.CommentSaveDTO;
import com.fiee.blog.modules.article.model.vo.CommentVO;
import com.fiee.blog.modules.article.param.CommentPageQueryParam;
import com.fiee.blog.modules.article.param.CommentQueryParam;
import com.fiee.blog.modules.article.param.ReplyPageQueryParam;

import java.util.List;

/**
* @author FIEE
* @description 针对表【tb_comment(文章评论及多级回复管理表)】的数据库操作Service
* @createDate 2026-06-20 20:08:28
*/
public interface CommentService extends IService<Comment> {
//    List<CommentVO> obtainCommentTreeByArticleId(Long articleId);
    boolean saveCommentOrReply(CommentSaveDTO dto);

//    Page<CommentVO> obtainCommentPageByArticleId(CommentPageQueryParam queryParam);

    IPage<CommentVO> obtainRootCommentPage(CommentPageQueryParam queryParam);
    IPage<CommentVO> obtainReplyPage(ReplyPageQueryParam queryParam);

    //后台增删改查
    IPage<Comment> getCommentPage(CommentQueryParam queryParam);
    boolean auditComment(CommentAuditDTO  auditDTO);
    boolean deleteCommentWithChildren(Long id);
    boolean deleteCommentsBatch(List<Long> ids);
}
