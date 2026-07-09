package com.fiee.blog.modules.article.model.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class AdjacentArticleDTO {
    private Long id;
    private String title;
}