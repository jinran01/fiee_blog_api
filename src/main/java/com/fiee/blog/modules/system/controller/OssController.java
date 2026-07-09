package com.fiee.blog.modules.system.controller;


import com.fiee.blog.common.annotation.Log;
import com.fiee.blog.common.result.Result;
import com.fiee.blog.common.storage.StorageSignFactory;
import com.fiee.blog.common.storage.StorageSignStrategy;
import com.fiee.blog.modules.system.model.vo.UploadSignVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;


@Tag(name = "对象存储管理", description = "提供OSS上传签名等服务")
@RestController
@RequestMapping("/api/v1/sys/oss")
public class OssController {

    @Autowired
    private StorageSignFactory factory;

//    @Log("获取上传签名")
    @Operation(summary = "获取上传签名", description = "前端在直传文件前需先获取此授权凭证")
    @GetMapping("/signature")
    public Result<UploadSignVO> getSignature(
            @Parameter(description = "上传文件类型: image(图片), text(文本/Markdown)")
            @RequestParam(value = "type", defaultValue = "image") String type) {
        // 1. 通过工厂自动匹配当前生效的存储策略（阿里云或七牛云）
        StorageSignStrategy strategy = factory.getStrategy();
        // 2. 计算签名数据并返回
        UploadSignVO signVO = strategy.generateSignature(type);

        return Result.success(signVO);
    }
}