package com.fiee.blog.modules.article.mapper;

import com.fiee.blog.modules.article.entity.Comment;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Map;

/**
* @author FIEE
* @description 针对表【tb_comment(文章评论及多级回复管理表)】的数据库操作Mapper
* @createDate 2026-06-20 20:08:28
* @Entity com.fiee.blog.modules.article.entity.Comment
*/
@Mapper
public interface CommentMapper extends BaseMapper<Comment> {

    /**
     * 批量统计指定主评论列表下已审核通过(status = 1)的子回复总数，消除 N+1 查询
     */
    List<Map<String, Object>> countApprovedRepliesByParentIds(@Param("parentIds") List<Long> parentIds);
}




