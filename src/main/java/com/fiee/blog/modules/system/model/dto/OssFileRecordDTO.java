package com.fiee.blog.modules.system.model.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

/**
 * OSS 直传完成后登记入库 DTO
 */
@Data
public class OssFileRecordDTO {

    @NotBlank(message = "文件 MD5 不能为空")
    @Pattern(regexp = "^[a-fA-F0-9]{32}$", message = "文件 MD5 格式不正确，需为 32 位十六进制字符串")
    private String fileMd5;

    @NotBlank(message = "OSS 相对路径(fileKey)不能为空")
    private String fileKey;

    private String fileUrl;

    @NotBlank(message = "原始文件名不能为空")
    private String originalName;

    private Long fileSize;

    private String contentType;

    private String bizType;
}
