package com.fiee.blog.modules.system.model.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * MD5 秒传校验返回结果
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class OssFileCheckVO {
    private boolean exists;
    private OssFileVO file;
}
