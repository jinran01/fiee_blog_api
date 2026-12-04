package com.fiee.blog.modules.system.model.dto;

import lombok.Data;

import java.util.List;

/**
 * 一键同步 OSS 历史存量文件请求参数（可选）
 */
@Data
public class OssSyncDTO {
    /**
     * 需要扫描同步的目录前缀列表（如 ["blog/images/", "blog/texts/"]）
     */
    private List<String> prefixes;
}
