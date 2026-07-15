package com.fiee.blog.modules.article.model.dto;

import lombok.Data;
import java.time.LocalDateTime;

@Data
public class RssArticleDTO {
    private Long id;
    private String title;
    private String summary;
    private String username; // 👈 优雅容纳联表查出来的作者名字
    private LocalDateTime createTime;
}