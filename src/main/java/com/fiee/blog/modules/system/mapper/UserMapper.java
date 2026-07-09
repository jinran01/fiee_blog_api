package com.fiee.blog.modules.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.fiee.blog.modules.system.entity.User;
import com.fiee.blog.modules.system.model.vo.UserVO;
import com.fiee.blog.modules.system.param.UserQueryParam;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
* @author FIEE
* @description 针对表【tb_user(系统用户表)】的数据库操作Mapper
* @createDate 2026-06-13 18:19:00
* @Entity com.fiee.blog.modules.article.entity.User
*/
@Mapper
public interface UserMapper extends BaseMapper<User> {
    /**
     * 通过用户id查询所有角色code
     * @param userId
     * @return
     */
    List<String> selectRoleCodesByUserId(@Param("userId") Long userId);

    /**
     * 通过用户id查询所有角色RoleName
     * @param userId
     * @return
     */
    UserVO selectRoleNameByUserId(@Param("userId") Long userId);

    // MyBatis-Plus 分页插件会自动拦截带有 IPage 参数的方法
    IPage<UserVO> selectUserPage(IPage<UserVO> page, @Param("param") UserQueryParam queryParam);
}




