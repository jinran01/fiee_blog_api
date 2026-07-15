package com.fiee.blog.modules.system.service;

public interface EsDownloadForOssService {
    /**
     * 🎯 专注一件事：传入 OSS/七牛云 相对路径，下载获取完整的纯文本字符串供 ES 分词
     */
    byte[] downloadTextFile(String relativePath);
}