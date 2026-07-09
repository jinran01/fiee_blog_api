package com.fiee.blog.common.storage;

import com.fiee.blog.modules.system.model.vo.UploadSignVO;

/**
 * 统一签名策略接口
 */
public interface StorageSignStrategy {
    
    /**
     * 获取当前策略支持的存储厂商类型
     */
    String getStorageType();

    /**
     * 生成前端直传所需的签名数据
     */
    UploadSignVO generateSignature(String fileName);
}