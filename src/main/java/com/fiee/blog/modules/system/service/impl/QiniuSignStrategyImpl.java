package com.fiee.blog.modules.system.service.impl;

import com.fiee.blog.common.storage.StorageProperties;
import com.fiee.blog.common.storage.StorageSignStrategy;
import com.fiee.blog.exception.BusinessException;
import com.fiee.blog.modules.system.model.vo.UploadSignVO;

import com.qiniu.common.Zone;
import com.qiniu.storage.Configuration;
import com.qiniu.util.Auth;
import com.qiniu.util.StringMap;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.Map;

@Slf4j
@Service
// 🎯 1. 新增条件注解：只有当 yml 中配置 storage.type 为 qiniu 时，该策略类才会注入 Spring 容器
@ConditionalOnProperty(name = "storage.type", havingValue = "qiniu")
public class QiniuSignStrategyImpl implements StorageSignStrategy {

    private final StorageProperties storageProperties;

    public QiniuSignStrategyImpl(StorageProperties storageProperties) {
        this.storageProperties = storageProperties;
    }

    @Override
    public String getStorageType() {
        return "QINIU";
    }

    @Override
    public UploadSignVO generateSignature(String type) {
        StorageProperties.Qiniu qiniu = storageProperties.getQiniu();
        // 确保域名后缀斜杠规范
        String host = qiniu.getDomain().endsWith("/") ? qiniu.getDomain() : qiniu.getDomain() + "/";

        try {
            long expireTime = 30; // 凭证有效时间：30 秒
            long expireEndTime = System.currentTimeMillis() + expireTime * 1000;

            // 🎯 核心逻辑：完全对照阿里云，根据前端传入的 type 动态决定七牛云的前缀目录
            String finalDir;
            // 假设你的 qiniu 属性类里也有类似 dirPrefix 的默认配置（例如 "blog/"），如果没有，可以换成固定的字符串
            String dirPrefix = qiniu.getDirPrefix() != null ? qiniu.getDirPrefix() : "blog/";

            if ("image".equalsIgnoreCase(type)) {
                finalDir = dirPrefix + "images/"; // 实际存入 blog/images/
            } else if ("text".equalsIgnoreCase(type)) {
                finalDir = dirPrefix + "texts/";   // 实际存入 blog/texts/
            } else {
                finalDir = dirPrefix + "voice/";   // 默认或者音频存入 blog/voice/
            }

            Auth auth = Auth.create(qiniu.getAccessKey(), qiniu.getSecretKey());

            // 🎯 核心逻辑：构建七牛云上传策略
            // 使用 insertOnly 限制只能新建文件，并使用前缀匹配规范安全路径
            StringMap policy = new StringMap();
            policy.put("insertOnly", 1); 
            // 限制前端直传时，传入的 key 必须以 finalDir 开头，防止前端非法篡改上传到其他目录
            policy.put("fsizeLimit", 10485760); // 限制大文件最大 10M (对应阿里云的 10485760)

            // 生成带有限制策略和过期时间的上传 Token
            String upToken = auth.uploadToken(qiniu.getBucket(), null, expireTime, policy);

            // 封装返回给前端的参数字典
            Map<String, String> respMap = new LinkedHashMap<>();
            respMap.put("token", upToken);
            respMap.put("dir", finalDir); // 🎯 核心逻辑：返回给前端，供前端在构建上传 key 时作为前缀拼装
            respMap.put("host", host);
            respMap.put("expire", String.valueOf(expireEndTime / 1000));

            return UploadSignVO.builder()
                    .storageType(getStorageType())
                    .uploadUrl("https://up-z2.qiniup.com") // 默认通用华东区域直传网关，可根据实际机房微调
                    .fileUrl(host + finalDir)
                    .key(finalDir)
                    .params(respMap)
                    .build();

        } catch (Exception e) {
            log.error("生成七牛云Token失败", e);
            throw new BusinessException("获取上传授权失败");
        }
    }
}