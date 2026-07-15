package com.fiee.blog.modules.article.controller;

import com.fiee.blog.common.result.Result;
import com.fiee.blog.common.storage.StorageSignStrategy;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 前台门户：系统参数与复水基座控制器
 * 🔓 免鉴权，不含任何直传签名密钥，仅提供云端存储基础 Host 地址
 */
@Tag(name = "前台门户-公开配置接口", description = "向全网公开博客所需的系统级只读参数（如 OSS 域名，用于正文图片复写）")
@RestController
@RequestMapping("/api/v1/public/system")
public class PortalSystemController {

    @Value("${storage.aliyun.endpoint}")
    private String endpoint;

    @Value("${storage.aliyun.bucket-name}")
    private String bucket;

    @Value("${storage.qiniu.domain}")
    private String domain;

//    @Autowired
//    private StorageSignFactory factory;
    @Autowired
    private StorageSignStrategy storageSignStrategy;

    @Operation(summary = "获取系统公用对象存储 Host", description = "供前台下载正文、拼接相对路径图片时使用")
    @GetMapping("/oss-host")
    public Result<Map<String, String>> getPublicOSSHost() {
//        StorageSignStrategy strategy = factory.getStrategy();
        String storageType = storageSignStrategy.getStorageType();
        String host;
        if (storageType.equalsIgnoreCase("qiniu")) {
            host = domain;
        }else {
            host = "https://" + bucket + "." + endpoint;
        }
        Map<String, String> res = new java.util.HashMap<>();
        res.put("host", host);
        return Result.success(res);
    }
}