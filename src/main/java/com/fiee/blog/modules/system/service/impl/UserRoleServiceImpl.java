package com.fiee.blog.modules.system.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.fiee.blog.modules.system.entity.UserRole;
import com.fiee.blog.modules.system.service.UserRoleService;
import com.fiee.blog.modules.system.mapper.UserRoleMapper;
import org.springframework.stereotype.Service;

/**
* @author FIEE
* @description 针对表【tb_user_role(用户和角色关联表)】的数据库操作Service实现
* @createDate 2026-06-14 23:42:42
*/
@Service
public class UserRoleServiceImpl extends ServiceImpl<UserRoleMapper, UserRole>
    implements UserRoleService{

}




