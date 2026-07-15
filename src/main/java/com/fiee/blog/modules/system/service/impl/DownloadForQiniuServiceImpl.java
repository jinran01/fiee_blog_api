package com.fiee.blog.modules.system.service.impl;

import com.fiee.blog.common.storage.StorageProperties;
import com.fiee.blog.modules.system.service.EsDownloadForOssService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.Objects;

@Slf4j
@Service
@ConditionalOnProperty(name = "storage.type", havingValue = "qiniu")
public class DownloadForQiniuServiceImpl implements EsDownloadForOssService {

    private final StorageProperties.Qiniu config;
    private final RestTemplate restTemplate;

    public DownloadForQiniuServiceImpl(StorageProperties properties, RestTemplate restTemplate) {
        this.config = properties.getQiniu();
        this.restTemplate = restTemplate;
    }

    @Override
    public byte[] downloadTextFile(String relativePath) {
        if (relativePath == null || relativePath.isEmpty()) return "".getBytes();
        String cleanPath = relativePath.startsWith("/") ? relativePath.substring(1) : relativePath;
        
        // 🎯 七牛云直接通过外网自定义域名拼接
        String fileUrl = config.getDomain() + "/" + cleanPath;
        log.info("🌐 [ES同步] 正在通过七牛云直链拉取正文: {}", fileUrl);
        return Objects.requireNonNull(restTemplate.getForObject(fileUrl, String.class)).getBytes();
    }
}