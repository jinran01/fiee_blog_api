package com.fiee.blog.modules.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * OSS 素材文件表实体
 *
 * @TableName tb_oss_file
 */
@TableName(value = "tb_oss_file")
@Data
public class OssFile implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 文件 MD5（32 位小写，秒传唯一索引）
     */
    private String fileMd5;

    /**
     * OSS 相对路径（如 blog/images/1781820798333_5519.png）
     */
    private String fileKey;

    /**
     * 完整公开访问 URL
     */
    private String fileUrl;

    /**
     * 原始文件名
     */
    private String originalName;

    /**
     * 文件大小（字节）
     */
    private Long fileSize;

    /**
     * MIME 类型（如 image/png）
     */
    private String contentType;

    /**
     * 业务类型：image / text
     */
    private String bizType;

    /**
     * 上传人用户 ID
     */
    private Long uploadUserId;

    /**
     * 创建时间
     */
    private LocalDateTime createTime;
}
