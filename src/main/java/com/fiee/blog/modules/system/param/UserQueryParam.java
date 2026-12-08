package com.fiee.blog.modules.system.param;


import com.fiee.blog.common.BasePageParam;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 用户条件查询对象
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class UserQueryParam extends BasePageParam {
    private String username;
    private Integer status;
    private Long roleId;
}