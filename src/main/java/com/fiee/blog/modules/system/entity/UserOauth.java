package com.fiee.blog.modules.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 用户第三方登录绑定表实体
 * 对应数据库表 tb_user_oauth，联合唯一索引 uk_provider_uid(provider, provider_user_id)
 */
@Data
@TableName("tb_user_oauth")
public class UserOauth {

    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 关联 tb_user.id
     */
    private Long userId;

    /**
     * 第三方平台标识：qq / github
     */
    private String provider;

    /**
     * 第三方平台唯一用户标识（QQ openid / GitHub id）
     */
    private String providerUserId;

    private LocalDateTime createTime;
}
