package com.fiee.blog.modules.article.model.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class MessageDTO {
    @NotBlank(message = "载波内容不得为空")
    @Size(max = 200, message = "为了大厅视觉安全，留言内容请克制在200字以内")
    private String content;
}