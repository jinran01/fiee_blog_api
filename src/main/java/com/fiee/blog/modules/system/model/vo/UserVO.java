package com.fiee.blog.modules.system.model.vo;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 用户管理返回给前端的 VO
 */
@Data
public class UserVO {
    private Long id;
    private String avatar;
    private String username;
    private String nickname;
    private Long roleId;
    private String roleCode;
    private List<String> roleName; // 前端表格展示的角色名
    private String loginIp;
    private Integer loginType;
    private LocalDateTime lastLoginTime;
    private Integer status;
    private Boolean online;
    private String createTime;
}