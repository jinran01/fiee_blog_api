package com.fiee.blog.modules.system.model.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 前台公开友链展示 VO（仅暴露展示字段，剥离 email、reason 等隐私与后台管理字段）
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "前台公开友链展示对象")
public class PortalFriendLinkVO {

    @Schema(description = "主键ID")
    private Long id;

    @Schema(description = "网站名称")
    private String linkName;

    @Schema(description = "网站链接")
    private String linkUrl;

    @Schema(description = "网站头像/Logo")
    private String linkAvatar;

    @Schema(description = "网站简介")
    private String linkIntro;
}
