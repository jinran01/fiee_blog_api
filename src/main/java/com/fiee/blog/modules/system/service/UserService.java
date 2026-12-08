package com.fiee.blog.modules.system.service;


import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.service.IService;
import com.fiee.blog.modules.system.entity.User;
import com.fiee.blog.modules.system.model.dto.*;
import com.fiee.blog.modules.system.model.vo.RespLoginVO;
import com.fiee.blog.modules.system.model.vo.UserProfileVO;
import com.fiee.blog.modules.system.model.vo.UserVO;
import com.fiee.blog.modules.system.param.UserQueryParam;
import com.fiee.blog.modules.system.param.UserResetPasswordDTO;

/**
* @author FIEE
* @description 针对表【tb_user(系统用户表)】的数据库操作Service
* @createDate 2026-06-13 18:19:00
*/
public interface UserService extends IService<User> {
    /**
     * 登录
     * @param loginDTO
     * @return
     */
    RespLoginVO login(ReqLoginDTO loginDTO);

    /**
     * 用户注册
     * @param registerDTO
     * @return
     */
    boolean register(RegisterDTO registerDTO);
    /**
     * 分页查询用户列表
     */
    IPage<UserVO> getUserPage(UserQueryParam queryParam);


    /**
     * 🎯 新增：获取当前在线用户的详细个人资料
     *
     * @return 个人资料展示对象 (VO)
     */
    UserProfileVO getUserProfile();

    /**
     * 🎯 新增：修改个人基本资料
     *
     * @param profileDTO 资料 DTO
     */
    void updateProfile(UpdateProfileDTO profileDTO);

    /**
     * 🎯 新增：修改个人安全密码并强制踢人下线
     *
     * @param passwordDTO 密码 DTO
     */
    void updatePassword(UpdatePasswordDTO passwordDTO);
    /**
     * 🎯 新增：管理员强制重置指定用户的登录密码
     *
     * @param resetDTO 重置参数 (id, password)
     */
    void resetPassword(UserResetPasswordDTO resetDTO);
    /**
     * 新增或编辑保存用户信息
     *
     * @param userDTO 用户接收参数传输对象 (含密码及关联角色ID)
     */
    void saveOrUpdateUser(UserDTO userDTO);

    /**
     * 注销并删除当前用户，强事务下级联清理关系
     *
     * @param id 用户主键ID
     */
    void deleteUser(Long id);

    /**
     * 一键快速更改用户启用/禁用状态
     *
     * @param id     用户主键ID
     * @param status 目标状态 (1:启用, 0:禁用)
     */
    void changeUserStatus(Long id, Integer status);

    /**
     * 管理员强制踢出指定用户的在线会话（Sa-Token）
     */
    void kickoutUser(Long id);


    boolean updateUserProfile(UserUpdateDto userUpdateDto);
    boolean sendEmailCode(String email);

    /**
     * 个人中心换绑邮箱：发送 6 位数字验证码（校验格式、查重、60s 频率限制、5 分钟有效）
     */
    void sendProfileEmailCode(ProfileEmailCodeDTO dto);

    /**
     * 个人中心换绑邮箱：核对验证码并更新当前登录用户邮箱
     */
    void bindProfileEmail(ProfileEmailBindDTO dto);

    /**
     * 第三方快捷登录用户首次设置本地登录账号（可选）与初始密码
     */
    void setupInitialCredentials(SetupCredentialsDTO dto);
}
