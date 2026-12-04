package com.fiee.blog.modules.system.model.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * OSS 素材文件返回 VO
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OssFileVO {
    private Long id;
    private String fileMd5;
    private String fileKey;
    private String fileUrl;
    private String originalName;
    private Long fileSize;
    private String contentType;
    private String bizType;
    private Long uploadUserId;
    private String createTime;
}
