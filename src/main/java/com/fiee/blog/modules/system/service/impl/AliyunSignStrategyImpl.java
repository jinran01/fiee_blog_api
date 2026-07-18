package com.fiee.blog.modules.system.service.impl;

import com.aliyun.oss.OSS;
import com.aliyun.oss.OSSClientBuilder;
import com.aliyun.oss.common.utils.BinaryUtil;
import com.aliyun.oss.model.MatchMode;
import com.aliyun.oss.model.PolicyConditions;
import com.fiee.blog.common.storage.StorageProperties;
import com.fiee.blog.common.storage.StorageSignStrategy;
import com.fiee.blog.exception.BusinessException;
import com.fiee.blog.modules.system.model.vo.UploadSignVO;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Map;

@Slf4j
@Service
@ConditionalOnProperty(name = "storage.type", havingValue = "aliyun")
public class AliyunSignStrategyImpl implements StorageSignStrategy {

    @Autowired
    private  StorageProperties storageProperties;
    private OSS ossClient; // 🎯 提成成员变量

//    public AliyunSignStrategyImpl(StorageProperties storageProperties) {
//        this.storageProperties = storageProperties;
//        // 🎯 在项目启动、注入 Bean 的时候就初始化好客户端，不要放进方法里！
//        StorageProperties.Aliyun aliyun = storageProperties.getAliyun();
//        this.ossClient = new OSSClientBuilder().build(aliyun.getEndpoint(), aliyun.getAccessKeyId(), aliyun.getAccessKeySecret());
//    }
    // 🎯 2. 使用 @PostConstruct 优雅初始化，符合 Spring 容器生命周期管理
    @PostConstruct
    public void init() {
        StorageProperties.Aliyun aliyun = storageProperties.getAliyun();
        this.ossClient = new OSSClientBuilder().build(aliyun.getEndpoint(), aliyun.getAccessKeyId(), aliyun.getAccessKeySecret());
    }
    @Override
    public String getStorageType() {
        return "ALIYUN";
    }
    @Override
    public UploadSignVO generateSignature(String type) {
        StorageProperties.Aliyun aliyun = storageProperties.getAliyun();
        String host = "https://" + aliyun.getBucketName() + "." + aliyun.getEndpoint();
//        OSS ossClient = new OSSClientBuilder().build(aliyun.getBucketName(), aliyun.getAccessKeyId(), aliyun.getAccessKeySecret());

        try {
            long expireTime = 30;
            long expireEndTime = System.currentTimeMillis() + expireTime * 1000;
            Date expiration = new Date(expireEndTime);

            // 🎯 核心逻辑：根据前端传入的 type 动态决定 OSS 的保存文件夹
            String finalDir; // 获取默认配置前缀，例如 "blog/"
            if ("image".equalsIgnoreCase(type)) {
                finalDir = aliyun.getDirPrefix() + "images/"; // 实际存入 blog/images/
            } else if ("text".equalsIgnoreCase(type)) {
                finalDir = aliyun.getDirPrefix() + "texts/";   // 实际存入 blog/texts/
            }else {
                finalDir = aliyun.getDirPrefix() + "voice/";
            }

            PolicyConditions policyConds = new PolicyConditions();
            policyConds.addConditionItem(PolicyConditions.COND_CONTENT_LENGTH_RANGE, 0, 10485760);
            // 🎯 核心逻辑：安全策略必须限制为当前动态拼接后的文件夹路径
            policyConds.addConditionItem(MatchMode.StartWith, PolicyConditions.COND_KEY, finalDir);

            String postPolicy = ossClient.generatePostPolicy(expiration, policyConds);
            byte[] binaryData = postPolicy.getBytes(StandardCharsets.UTF_8);
            String encodedPolicy = BinaryUtil.toBase64String(binaryData);
            String postSignature = ossClient.calculatePostSignature(postPolicy);

            Map<String, String> respMap = new LinkedHashMap<>();
            respMap.put("OSSAccessKeyId", aliyun.getAccessKeyId());
            respMap.put("policy", encodedPolicy);
            respMap.put("signature", postSignature);
            respMap.put("dir", finalDir); // 🎯 核心逻辑：将动态目录返回给前端，供其构建上传 key
            respMap.put("host", host);
            respMap.put("expire", String.valueOf(expireEndTime / 1000));

            return UploadSignVO.builder()
                    .storageType(getStorageType())
                    .uploadUrl("https://" + aliyun.getBucketName() + "." + aliyun.getEndpoint())
                    .fileUrl(host +"/"+ finalDir)
                    .key(finalDir)
                    .params(respMap)
                    .build();
//            return respMap;
        } catch (Exception e) {
            log.error("生成OSS签名失败", e);
            throw new BusinessException("获取上传授权失败");
        }
    }
    // 🎯 4. 新增：将客户端的关闭行为交给 Spring 容器销毁生命周期，避免连接泄漏
    @PreDestroy
    public void destroy() {
        if (ossClient != null) {
            ossClient.shutdown();
            log.info("🔌 [签名中心] 阿里云 OSS 签名客户端已安全关闭。");
        }
    }
}