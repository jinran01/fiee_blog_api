package com.fiee.blog.modules.system.service.impl;

import com.fiee.blog.common.storage.StorageProperties;
import com.fiee.blog.modules.system.service.EsDownloadForOssService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

@Slf4j
@Service
@ConditionalOnProperty(name = "storage.type", havingValue = "aliyun")
public class DownloadForAliyunServiceImpl implements EsDownloadForOssService {

    private final StorageProperties.Aliyun config;
    private final RestTemplate restTemplate;

    public DownloadForAliyunServiceImpl(StorageProperties properties, RestTemplate restTemplate) {
        this.config = properties.getAliyun();
        this.restTemplate = restTemplate;
    }

    @Override
    public byte[] downloadTextFile(String relativePath) {
        if (relativePath == null || relativePath.isEmpty()) return "".getBytes();
        String cleanPath = relativePath.startsWith("/") ? relativePath.substring(1) : relativePath;

        // 🎯 阿里云公共读标准域名拼接规则
        String fileUrl = String.format("https://%s.%s/%s", config.getBucketName(), config.getEndpoint(), cleanPath);
        log.info("🌐 [ES同步] 正在通过阿里云直链拉取正文: {}", fileUrl);
//        byte[] responses = restTemplate.getForObject(fileUrl, byte[].class);
        return restTemplate.getForObject(fileUrl, byte[].class);
    }
}