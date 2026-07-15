package com.fiee.blog.modules.article.model.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.io.Serializable;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ArticleSyncSearchDTO implements Serializable {
    private static final long serialVersionUID = 1L;

    private Long id;         // 文章ID
    private String title;    // 文章标题
    private String summary;  // 文章摘要
    private String authorName; // 作者名称
    private String ossPath;  // 🎯 核心核心：只传路径（如 /markdown/2026/07/1.md）
}