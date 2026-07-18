package com.fiee.blog.modules.article.model.dto;

import lombok.Data;
import java.io.Serializable;

@Data
public class CommentEmailMsgDTO implements Serializable {
    private static final long serialVersionUID = 1L;

    private String toEmail;         // 接收人邮箱
    private String subject;         // 邮件主题
    
    // 传递给 HTML 模板的变量
    private String title;           // 邮件大标题
    private String greeting;        // 称呼（如：Hi Fiee）
    private String intro;           // 导语
    private String parentAuthor;    // 原评论作者
    private String parentContent;   // 原评论内容
    private String activeAuthor;    // 新评论作者
    private String activeContent;   // 新评论内容
    private String articleUrl;      // 文章跳转链接
}