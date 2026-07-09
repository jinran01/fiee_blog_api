package com.fiee.blog.modules.system.model.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

@Data
@Schema(description = "用户管理接收前端参数的 DTO")
public class UserDTO {

    @Schema(description = "用户ID")
    private Long id;

    @Schema(description = "登录账号")
    private String username;

    @Schema(description = "初始密码")
    private String password;

    @Schema(description = "用户昵称")
    private String nickname;

    @Schema(description = "头像相对路径")
    private String avatar; // 🎯 核心修复：补充该字段以接收前端上传成功后的 OSS 相对路径

    @Schema(description = "分配的角色ID集合")
    private List<Long> roleIds; // 🎯 核心修改：升级为角色 ID 集合，支持多对多关系绑定
}