package com.fiee.blog.common.storage;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "storage")
public class StorageProperties {
    
    // 核心开关：aliyun 或 qiniu
    private String type; 
    
    private Aliyun aliyun = new Aliyun();
    private Qiniu qiniu = new Qiniu();

    @Data
    public static class Aliyun {
        private String endpoint;
        private String accessKeyId;
        private String accessKeySecret;
        private String bucketName;
        private String dirPrefix;
    }

    @Data
    public static class Qiniu {
        private String accessKey;
        private String secretKey;
        private String bucket;
        private String domain;
        private String dirPrefix;
    }
}