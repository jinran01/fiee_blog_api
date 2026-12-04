package com.fiee.blog.modules.system.model.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 一键同步 OSS 历史文件返回结果
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class OssSyncVO {
    private int syncedCount;
    private int skippedCount;
}
