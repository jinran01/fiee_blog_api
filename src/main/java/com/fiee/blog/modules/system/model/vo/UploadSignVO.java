package com.fiee.blog.modules.system.model.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.util.Map;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UploadSignVO {
    private String storageType;         // 当前生效的厂商（ALIYUN / QINIU）
    private String uploadUrl;           // 前端 POST 表单请求的真实云网关 URL
    private String fileUrl;             // 上传成功后，文件的公网绝对访问路径
    private String key;                 // 云端存储的相对路径与文件名（如 avatar/xxx.png）
    private Map<String, String> params; // 前端表单中必须携带的核心凭证参数（Policy/Token等）
}