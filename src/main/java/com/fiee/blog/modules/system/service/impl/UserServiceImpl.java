package com.fiee.blog.modules.system.service.impl;

import cn.dev33.satoken.exception.NotLoginException;
import cn.dev33.satoken.secure.BCrypt;
import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.fiee.blog.exception.BusinessException;
import com.fiee.blog.modules.article.entity.Article;
import com.fiee.blog.modules.article.mapper.ArticleMapper;
import com.fiee.blog.modules.system.entity.Role;
import com.fiee.blog.modules.system.entity.SysConfig;
import com.fiee.blog.modules.system.entity.User;
import com.fiee.blog.modules.system.entity.UserOauth;
import com.fiee.blog.modules.system.entity.UserRole;
import com.fiee.blog.modules.system.mapper.UserMapper;
import com.fiee.blog.modules.system.mapper.UserOauthMapper;
import com.fiee.blog.modules.system.model.dto.*;
import com.fiee.blog.modules.system.model.vo.RespLoginVO;
import com.fiee.blog.modules.system.model.vo.UserProfileVO;
import com.fiee.blog.modules.system.model.vo.UserVO;
import com.fiee.blog.modules.system.param.UserQueryParam;
import com.fiee.blog.modules.system.param.UserResetPasswordDTO;
import com.fiee.blog.modules.system.service.RoleService;
import com.fiee.blog.modules.system.service.SysConfigService;
import com.fiee.blog.modules.system.service.UserRoleService;
import com.fiee.blog.modules.system.service.UserService;
import com.fiee.blog.utils.IpUtils;
import com.fiee.blog.utils.RedisUtils;
import com.fiee.blog.utils.TransactionAfterCommitUtils;
import jakarta.validation.Validator;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;


import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.TimeUnit;


import static com.fiee.blog.config.RabbitMqConfig.MAIL_CODE_ROUTING_KEY;
import static com.fiee.blog.config.RabbitMqConfig.MAIL_EXCHANGE;


/**
* @author FIEE
* @description 针对表【tb_user(系统用户表)】的数据库操作Service实现
* @createDate 2026-06-13 18:19:00
*/
@Slf4j
@Service
public class UserServiceImpl extends ServiceImpl<UserMapper, User>
    implements UserService {
    @Autowired
    private UserRoleService userRoleService;
    @Autowired
    private SysConfigService sysConfigService;
    @Autowired
    private RoleService roleService;
    @Autowired
    private ArticleMapper articleMapper;
    @Autowired
    private RedisUtils redisUtils;
    @Autowired
    private RabbitTemplate rabbitTemplate;
    @Autowired
    private Validator validator;
    @Autowired
    private RbacAuthCacheService rbacAuthCacheService;
    @Autowired
    private UserOauthMapper userOauthMapper;

    private static final String CODE_PREFIX = "USER_BIND:CODE:";
    private static final String PROFILE_EMAIL_CODE_PREFIX = "blog:profile:email:code:";
    private static final String PROFILE_EMAIL_RATE_PREFIX = "blog:profile:email:rate:";
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    @Override
    public RespLoginVO login(ReqLoginDTO loginDTO) {

        // 1. 支持使用【用户名】或【已绑定邮箱】登录
        String account = loginDTO.username() != null ? loginDTO.username().trim() : "";
        User user = this.getOne(new LambdaQueryWrapper<User>()
                .eq(User::getIsDeleted, 0)
                .and(w -> w.eq(User::getUsername, account).or().eq(User::getEmail, account))
                .last("LIMIT 1")
        );

        // 2. 账号存在性校验
        if (user == null) {
            throw new BusinessException(401, "用户名或密码错误");
        }

        // 3. 账号状态校验 (0-禁用，1-正常)
        if (user.getStatus() == 0) {
            throw new BusinessException(403, "该账号已被禁用，请联系管理员");
        }

        // 3.5 第三方快捷登录且尚未设置本地密码的账号，给出清晰引导
        if (Objects.equals(user.getHasPassword(), 0)) {
            throw new BusinessException(400, "该账号尚未设置登录密码，请先使用 QQ/GitHub 登录并在个人中心设置密码");
        }
        // 4. 核心：密码 BCrypt 强哈希校验
        // loginDTO.password() 是前端传来的明文，user.getPassword() 是数据库存的密文
        boolean isPasswordMatch = BCrypt.checkpw(loginDTO.password(), user.getPassword());
        if (!isPasswordMatch) {
            throw new BusinessException(401,"用户名或密码错误");
        }

        // 5. 密码正确，调用 Sa-Token 框架执行登录
        // 这一步会在底层：生成 Token、绑定用户ID、将 Token 关系写入 Redis 缓存
        StpUtil.login(user.getId());
        //更新登录ip和时间
        //从当前线程上下文中获取全局 Request 对象
        ServletRequestAttributes attributes = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        if (attributes == null) {
            user.setLoginIp("127.0.0.1");
        }else {
            user.setLoginIp(IpUtils.getIpAddress(attributes.getRequest()));
        }
        user.setLastLoginTime(LocalDateTime.now());
        this.updateById(user);

        // 6. 组装返回给前端的数据 (附带角色列表与管理员标识，供前台控制「控制台」按钮显隐)
        List<String> roles = StpUtil.getRoleList();
        boolean isAdmin = roles != null && roles.stream().anyMatch("admin"::equalsIgnoreCase);
        return new RespLoginVO(
                StpUtil.getTokenValue(),
                user.getUsername(),
                user.getNickname(),
                user.getAvatar(),
                user.getEmail(),
                user.getPhone(),
                isAdmin,
                roles != null ? roles : Collections.emptyList()
        );
    }

    @Override
    public boolean register(RegisterDTO registerDTO) {
        // 🎯 1. 核心联动：校验全局网站配置中的“新用户注册开关”
        SysConfig allowRegister = sysConfigService.getOne(
                new LambdaQueryWrapper<SysConfig>().eq(SysConfig::getConfigKey, "allowRegister")
        );

        if (!"1".equals(allowRegister.getConfigValue())) {
            throw new BusinessException(403,"当前站点已关闭新用户自主注册通道，请联系管理员开户");
        }

        // 2. 唯一性校验：检查用户名是否已被注册
        Long countByUsername = baseMapper.selectCount(
                new LambdaQueryWrapper<User>().eq(User::getUsername, registerDTO.getUsername())
        );
        if (countByUsername > 0) {
            throw new BusinessException(400, "该用户名已被占用");
        }

        // 3. 唯一性校验：检查邮箱是否已被绑定
//        Long countByEmail = baseMapper.selectCount(
//                new LambdaQueryWrapper<User>().eq(User::getEmail, registerDTO.getEmail())
//        );
//        if (countByEmail > 0) {
//            throw new CustomException(400, "该邮箱已被注册");
//        }
        //获取默认头像
        SysConfig defaultAvatar = sysConfigService.getOne(
                new LambdaQueryWrapper<SysConfig>().eq(SysConfig::getConfigKey, "defaultAvatar")
        );
        boolean flag;
        // 4. 组装实体并加密密码
        User user = new User();
        user.setUsername(registerDTO.getUsername());
        //随机设置nickname
        String randomSuffix = UUID.randomUUID().toString().substring(0, 6); // 截取 UUID 前 4 位
        user.setNickname("fiee_" + randomSuffix);
        // 🔒 使用 BCrypt 进行安全哈希加盐加密，拒绝明文落库
        user.setPassword(BCrypt.hashpw(registerDTO.getPassword()));
        user.setHasPassword(1);
        user.setAvatar(defaultAvatar.getConfigValue());
        // 设置默认状态 (1-正常, 0-禁用) 以及默认角色 (如普通会员 user)
        user.setStatus(1);
        flag = baseMapper.insert(user) > 0;
        //设置角色
        Long userId = user.getId();
        Long roleId = roleService.getOne(new LambdaQueryWrapper<Role>().eq(Role::getRoleCode, "user")).getId();
        UserRole userRole = new UserRole();
        userRole.setUserId(userId);
        userRole.setRoleId(roleId);
        userRoleService.save(userRole);
        // 5. 写入数据库
        return flag;
    }

    /**
     * 🎯 实现：管理员强制重置用户密码
     * 事务控制、BCrypt 哈希、内置 admin 安全防护、会话全终端强制注销踢下线
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void resetPassword(UserResetPasswordDTO resetDTO) {
        // 1. 验证目标用户存在性
        User user = this.getById(resetDTO.getId());
        if (user == null) {
            throw new BusinessException(400,"重置密码失败：账号信息无效或已被锁定");
        }

        // 2. 🛡️ 安全验证阻断：防止他人强行重置超级管理员密码，只能由其本人在“个人中心”自主修改
        if (isSuperAdmin(user.getId())) {
            Long currentUserId = StpUtil.getLoginIdAsLong();
            if (!user.getId().equals(currentUserId)) {
                throw new BusinessException(403, "安全限制：禁止由他人强制重置超级管理员的密码！");
            }
        }

        // 3. 将新密码剔除首尾空白后，使用 BCrypt 进行高强度单向散列加密
        String hashedNewPassword = BCrypt.hashpw(resetDTO.getPassword().trim(), BCrypt.gensalt());
        user.setPassword(hashedNewPassword);
        user.setHasPassword(1);
        user.setUpdateTime(LocalDateTime.now());
        this.updateById(user);

        // 4. 🎯 安全闭环：事务提交后利用 Sa-Token 全设备强制下线踢人，使用户当前的登录 Token 立刻失效
        forceLogoutAfterCommit(user.getId());
    }
    @Override
    public IPage<UserVO> getUserPage(UserQueryParam queryParam) {
        // 1. 利用 BasePageParam 提供的方法直接构建分页对象
        Page<UserVO> page = queryParam.buildPage();

        // 2. 直接调用 Mapper 层的联表查询 SQL
        IPage<UserVO> result = baseMapper.selectUserPage(page, queryParam);

        // 3. 回填 Sa-Token 实时在线状态（过滤掉已失效或因 active-timeout 冻结的僵尸 Token）
        if (result != null && result.getRecords() != null) {
            for (UserVO vo : result.getRecords()) {
                if (vo == null || vo.getId() == null) {
                    continue;
                }
                vo.setOnline(isUserOnline(vo.getId()));
            }
        }
        return result;
    }

    /**
     * 判断指定用户是否存在至少一个有效且未因 active-timeout 冻结的活跃 Token
     */
    private boolean isUserOnline(Long userId) {
        try {
            List<String> tokens = StpUtil.getTokenValueListByLoginId(userId);
            if (tokens == null || tokens.isEmpty()) {
                return false;
            }
            for (String token : tokens) {
                if (token == null || token.isBlank()) {
                    continue;
                }
                Object loginId = StpUtil.getLoginIdByToken(token);
                if (loginId == null || NotLoginException.ABNORMAL_LIST.contains(String.valueOf(loginId))) {
                    continue;
                }
                long activeTimeout = StpUtil.stpLogic.getTokenActiveTimeoutByToken(token);
                if (activeTimeout > 0 || activeTimeout == -1) {
                    return true;
                }
            }
            return false;
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * 🎯 实现：安全拉取当前在线用户的详细个人资料
     */
    @Override
    public UserProfileVO getUserProfile() {
        // 1. 从 Sa-Token 上下文中拉取当前登录用户的会话 ID
        Long currentUserId = StpUtil.getLoginIdAsLong();

        // 2. 联表查询该用户的完整信息
        User user = this.getById(currentUserId);
        if (user == null) {
            throw new BusinessException(400,"读取个人资料失败：账号信息无效或已被锁定");
        }

        // 3. 转换并封装成 VO
        UserProfileVO profileVO = new UserProfileVO();
        BeanUtils.copyProperties(user, profileVO);

        // 4. 获取用户角色名 (直接复用已有的 UserMapper 联表 SQL，或者通过简单的单条匹配赋值)
        // 也可以通过 user_role 关系查找角色，此处为了高内聚，直接查询角色
        UserVO vos = baseMapper.selectRoleNameByUserId(currentUserId);

        profileVO.setRoleName(vos.getRoleName());

        // 5. 格式化注册时间与本地密码设置标记
        if (user.getCreateTime() != null) {
            profileVO.setCreateTime(user.getCreateTime().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")));
        }
        profileVO.setHasPassword(!Objects.equals(user.getHasPassword(), 0));

        return profileVO;
    }

    /**
     * 🎯 实现：更新个人基本资料
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateProfile(UpdateProfileDTO profileDTO) {
        Long currentUserId = StpUtil.getLoginIdAsLong();
        User user = this.getById(currentUserId);
        if (user == null) {
            throw new BusinessException(401,"更新失败：当前登录状态已失效");
        }

        // 修改更新字段（密保邮箱已独立至 /user/profile/email 走验证码换绑，此处不再允许直接覆写 email）
        user.setNickname(profileDTO.getNickname().trim());
        user.setPhone(profileDTO.getPhone());
        if (profileDTO.getAvatar() != null && !profileDTO.getAvatar().trim().isEmpty()) {
            user.setAvatar(profileDTO.getAvatar());
        }

        this.updateById(user);
    }

    /**
     * 🎯 实现：安全修改个人密码
     * 采用强事务控制 + BCrypt 算法比对，修改成功后强制全终端踢人下线，防止会话残留风险
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updatePassword(UpdatePasswordDTO passwordDTO) {
        Long currentUserId = StpUtil.getLoginIdAsLong();
        User user = this.getById(currentUserId);
        if (user == null) {
            throw new BusinessException(401,"修改密码失败：登录状态已失效");
        }

        // 1. 安全校验：使用 BCrypt 安全比对原密码（防止明文碰撞）
        // ⚠️ 说明：如果您的项目使用 MD5 加密，可以使用对应 MD5 比对。这里采用 Sa-Token 标准推荐的 BCrypt
        if (!BCrypt.checkpw(passwordDTO.getOldPassword(), user.getPassword())) {
            throw new BusinessException(403,"验证失败：原密码（旧密码）输入错误");
        }

        // 2. 规则校验：新旧密码不能相同
        if (passwordDTO.getOldPassword().equals(passwordDTO.getNewPassword())) {
            throw new BusinessException(400,"安全限制：新密码不能与原密码相同");
        }

        // 3. 加密新密码落库
        String hashedNewPassword = BCrypt.hashpw(passwordDTO.getNewPassword(), BCrypt.gensalt());
        user.setPassword(hashedNewPassword);
        user.setHasPassword(1);
        this.updateById(user);

        // 4. 🎯 安全拦截闭环：利用 Sa-Token 的踢人下线机制，强制销毁当前用户在所有设备上的登录状态
        // 这样可以立刻清除 Token 缓存，强迫前端页面在弹窗后返回登录页重试，符合高安全性审计要求
        StpUtil.logout(currentUserId);
    }

    /**
     * 新增或编辑保存用户落库，内置强安全规则审查
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void saveOrUpdateUser(UserDTO userDTO) {
        if (userDTO.getUsername() == null || userDTO.getUsername().trim().isEmpty()) {
            throw new BusinessException(400,"操作受阻：登录账号(Username)不能为空");
        }
        if (userDTO.getNickname() == null || userDTO.getNickname().trim().isEmpty()) {
            throw new BusinessException(400,"操作受阻：用户昵称(Nickname)不能为空");
        }

        String trimmedUsername = userDTO.getUsername().trim();

        // 1. 重名拦截校验
        LambdaQueryWrapper<User> query = new LambdaQueryWrapper<User>()
                .eq(User::getUsername, trimmedUsername);
        if (userDTO.getId() != null) {
            query.ne(User::getId, userDTO.getId()); // 若为编辑，排除主键自身
        }
        if (this.count(query) > 0) {
            throw new BusinessException(400,"操作受阻：登录账号 \"" + trimmedUsername + "\" 已被他人占用");
        }

        User user = new User();
        BeanUtils.copyProperties(userDTO, user);
        user.setUsername(trimmedUsername);

        if (userDTO.getId() == null) {
            // A. 新增场景：初始密码必填，执行散列哈希
            if (userDTO.getPassword() == null || userDTO.getPassword().trim().isEmpty()) {
                throw new BusinessException("安全限制：新增用户初始密码不能为空");
            }
            user.setPassword(BCrypt.hashpw(userDTO.getPassword().trim(), BCrypt.gensalt()));
            user.setHasPassword(1);
            user.setStatus(1); // 默认启用状态
            user.setCreateTime(LocalDateTime.now());
            user.setUpdateTime(LocalDateTime.now());
            this.save(user);
        } else {
            // B. 编辑场景：如果传入新密码则重新加密替换，否则保留老加密密码不作干涉
            User oldUser = this.getById(userDTO.getId());
            if (oldUser == null) {
                throw new BusinessException(400,"保存失败：目标用户无效或者已被锁定");
            }
            boolean passwordChanged = userDTO.getPassword() != null && !userDTO.getPassword().trim().isEmpty();
            if (passwordChanged) {
                if (isSuperAdmin(oldUser.getId()) && !oldUser.getId().equals(StpUtil.getLoginIdAsLong())) {
                    throw new BusinessException(403, "安全限制：禁止由他人修改超级管理员的密码！");
                }
                user.setPassword(BCrypt.hashpw(userDTO.getPassword().trim(), BCrypt.gensalt()));
            } else {
                user.setPassword(oldUser.getPassword()); // 沿用历史加密套件，不重新置空
            }
            user.setUpdateTime(LocalDateTime.now());
            this.updateById(user);

            if (passwordChanged) {
                forceLogoutAfterCommit(user.getId());
            }
        }

        // 2. 强一致性绑定多对多用户角色
// 🎯 多角色批量覆盖写入算法 (加在 UserServiceImpl 的 saveOrUpdateUser 方法末尾)
        if (userDTO.getRoleIds() != null && !userDTO.getRoleIds().isEmpty()) {
            // 1. 清空旧角色关联映射 (防止数据残留)
            userRoleService.remove(new LambdaQueryWrapper<UserRole>().eq(UserRole::getUserId, user.getId()));

            // 2. 遍历批量写入全新角色关联
            for (Long roleId : userDTO.getRoleIds()) {
                if (roleId != null) {
                    UserRole userRole = new UserRole();
                    userRole.setRoleId(roleId);
                    userRole.setUserId(user.getId());
                    userRoleService.save(userRole);
                }
            }
            // 3. 事务提交后失效该用户的角色缓存，避免并发读回填旧数据
            Long targetUserId = user.getId();
            TransactionAfterCommitUtils.runAfterCommit(() -> rbacAuthCacheService.evictUserRolesCache(targetUserId));
        }
    }

    /**
     * 安全级联物理删除用户主体
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteUser(Long id) {
        User user = this.getById(id);
        if (user == null) {
            throw new BusinessException(400,"注销失败：目标用户无效或已被锁定");
        }

        // 🎯 核心点：基于角色实时校验阻断超级管理员物理注销，并禁止删除当前登录账号自身
        if (isSuperAdmin(id)) {
            throw new BusinessException(403, "安全限制：超级管理员账户禁止被注销或物理清除！");
        }
        if (Objects.equals(id, StpUtil.getLoginIdAsLong())) {
            throw new BusinessException(403, "安全限制：不能删除当前正在登录的账号！");
        }

        // 1. 清理 tb_user_role 与 tb_user_oauth 关联关系
        userRoleService.remove(new LambdaQueryWrapper<UserRole>().eq(UserRole::getUserId, id));
        userOauthMapper.delete(new LambdaQueryWrapper<UserOauth>().eq(UserOauth::getUserId, id));
        // 2. 先把该用户的所有文章所有权，转移给系统管理员（假设管理员 ID 为 1）
        articleMapper.update(new LambdaUpdateWrapper<Article>()
                .eq(Article::getCreator, id)
                .set(Article::getCreator, 1L) // 🎯 转移给管理员
        );
        // 3. 最终移除用户本身
        this.removeById(id);
        // 4. 事务提交后清理角色缓存并强制全端踢下线
        TransactionAfterCommitUtils.runAfterCommit(() -> rbacAuthCacheService.evictUserRolesCache(id));
        forceLogoutAfterCommit(id);
    }

    /**
     * 一键更改用户状态
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void changeUserStatus(Long id, Integer status) {
        if (!Objects.equals(status, 0) && !Objects.equals(status, 1)) {
            throw new BusinessException(400, "非法状态值：仅支持 0(禁用) 或 1(启用)");
        }

        User user = this.getById(id);
        if (user == null) {
            throw new BusinessException(400,"更新失败：目标用户无效或已被锁定");
        }

        // 🎯 核心点：禁止禁用超级管理员或当前登录账号自身
        if (Objects.equals(status, 0)) {
            if (isSuperAdmin(id)) {
                throw new BusinessException(403, "安全限制：超级管理员账户处于最高授权底线，禁止被禁用！");
            }
            if (Objects.equals(id, StpUtil.getLoginIdAsLong())) {
                throw new BusinessException(403, "安全限制：不能禁用当前正在登录的账号！");
            }
        }

        user.setStatus(status);
        user.setUpdateTime(LocalDateTime.now());
        this.updateById(user);

        // 禁用账号后，事务提交即刻清理角色缓存并全端踢下线，旧 Token 立即失效
        if (Objects.equals(status, 0)) {
            TransactionAfterCommitUtils.runAfterCommit(() -> rbacAuthCacheService.evictUserRolesCache(id));
            forceLogoutAfterCommit(id);
        }
    }

    @Override
    public void kickoutUser(Long id) {
        if (id == null) {
            throw new BusinessException(400, "用户 ID 不能为空");
        }
        if (Objects.equals(id, StpUtil.getLoginIdAsLong())) {
            throw new BusinessException(400, "不能强制下线当前登录账号");
        }
        User user = this.getById(id);
        if (user == null) {
            throw new BusinessException(404, "目标用户不存在");
        }
        if (isSuperAdmin(id)) {
            throw new BusinessException(403, "安全限制：超级管理员账户禁止被强制下线！");
        }
        StpUtil.kickout(id);
    }

    @Override
    public boolean updateUserProfile(UserUpdateDto dto) {
        Object loginId = StpUtil.getLoginId();
        // 1. 从云端数据库中扒出该用户尚未被修改前的原始档案
        User originalUser = baseMapper.selectById(String.valueOf(loginId));
        if (originalUser == null) {
            return false;
        }

        // 提取旧邮箱与新输入邮箱进行数据对齐判定
        String originalEmail = originalUser.getEmail() != null ? originalUser.getEmail().trim() : "";
        String newInputEmail = dto.getEmail() != null ? dto.getEmail().trim() : "";

        // 🎯 破局核心分水岭：判定邮箱是否发生了实质性改动
        if (!newInputEmail.equals(originalEmail)) {

            // 分支 A：如果新输入的是一个有效的邮箱（说明用户在执行【绑定新邮箱】或【换绑】操作）
            if (!newInputEmail.isEmpty()) {
                String codeKey = CODE_PREFIX + newInputEmail;
                String cachedCode = redisUtils.get(codeKey);

                // 强制防御拦截：验证码空、或不匹配直接打回阻断
                if (cachedCode == null || !cachedCode.equals(dto.getEmailCode())) {
                    throw new BusinessException(400,"验证码错误！");
                }

                // 校验成功，就地物理擦除该验证码，防止被二次重放注入
                redisUtils.delete(codeKey);
            }
            // 分支 B：如果新输入的是空串（对应前端你刚刚做好的 [一键解绑邮箱] 动作）
            // 此时 newInputEmail 为 ""，符合外层 !equals 条件，直接放行清除！不需要验证码
        }
        // 分支 C：如果 newInputEmail.equals(originalEmail)，说明用户“根本没碰邮箱框”，免验直接放行！

        // 2. 数据完美合拢，顺畅持久化落库
        originalUser.setNickname(dto.getNickname());
        originalUser.setAvatar(dto.getAvatar());
        originalUser.setPhone(dto.getPhone());
        originalUser.setEmail(newInputEmail); // 如果是解绑，这里数据库会被覆写更新为空串 ""

        baseMapper.updateById(originalUser);

        // 3. 向前端吐出规范的 200 JSON 结构体资产，供前端复水 localStorage
        return true;
    }


    @Override
    public boolean sendEmailCode(String email) {
        String codeKey = "USER_BIND:CODE:" + email;

        // 2. 使用加密安全随机数生成 6 位数字验证码
        String code = String.format("%06d", SECURE_RANDOM.nextInt(1_000_000));

        // 3. 塞入 Redis，5 分钟生存线槽
        redisUtils.set(codeKey, code, 5, TimeUnit.MINUTES);

        // 4. 🎯 核心消峰点：打包消息，0 秒扔进 MQ 异步传输通道，直接向前端返回 200 状态码
        Map<String, String> msgMap = new HashMap<>();
        msgMap.put("email", email);
        msgMap.put("code", code);

        try {
            rabbitTemplate.convertAndSend(
                    MAIL_EXCHANGE,
                    MAIL_CODE_ROUTING_KEY,
                    msgMap
            );
        } catch (Exception mqErr) {
            // 容错恢复：MQ 崩溃时擦除 Redis 防线
            redisUtils.delete(codeKey);
            throw  new BusinessException(500,"消息队列投递失败，远端 MQ 无法连通。");
        }

        return true;
    }

    @Override
    public void sendProfileEmailCode(ProfileEmailCodeDTO dto) {
        Long currentUserId = StpUtil.getLoginIdAsLong();
        User currentUser = this.getById(currentUserId);
        if (currentUser == null) {
            throw new BusinessException(401, "登录状态已失效，请重新登录");
        }

        String normalizedEmail = dto.getEmail().trim().toLowerCase();

        // 1. 若与当前已绑定邮箱一致，提示无需重复换绑
        if (currentUser.getEmail() != null && normalizedEmail.equalsIgnoreCase(currentUser.getEmail().trim())) {
            throw new BusinessException(400, "该邮箱已与当前账号绑定，请输入新的邮箱地址");
        }

        // 2. 校验邮箱是否已被其他未删除账号占用
        Long occupiedCount = baseMapper.selectCount(new LambdaQueryWrapper<User>()
                .eq(User::getEmail, normalizedEmail)
                .ne(User::getId, currentUserId)
                .eq(User::getIsDeleted, 0));
        if (occupiedCount != null && occupiedCount > 0) {
            throw new BusinessException(400, "该邮箱已被其他账号绑定，请更换其他邮箱");
        }

        // 3. 60 秒发送频率限制（按用户 + 邮箱双重维度防刷，原子 SET NX EX）
        String userRateKey = PROFILE_EMAIL_RATE_PREFIX + "uid:" + currentUserId;
        String emailRateKey = PROFILE_EMAIL_RATE_PREFIX + "mail:" + normalizedEmail;
        if (!Boolean.TRUE.equals(redisUtils.setIfAbsent(userRateKey, "1", 60, TimeUnit.SECONDS))) {
            throw new BusinessException(429, "验证码发送过于频繁，请 60 秒后再试");
        }
        if (!Boolean.TRUE.equals(redisUtils.setIfAbsent(emailRateKey, "1", 60, TimeUnit.SECONDS))) {
            redisUtils.delete(userRateKey);
            throw new BusinessException(429, "该邮箱请求验证码过于频繁，请 60 秒后再试");
        }

        // 4. 生成 6 位安全随机数字验证码并写入 Redis（绑定 userId + email，5 分钟过期）
        String code = String.format("%06d", SECURE_RANDOM.nextInt(1_000_000));
        String codeKey = PROFILE_EMAIL_CODE_PREFIX + currentUserId + ":" + normalizedEmail;
        redisUtils.set(codeKey, code, 5, TimeUnit.MINUTES);

        // 5. 投递至 RabbitMQ 异步发送验证码邮件
        Map<String, String> msgMap = new HashMap<>();
        msgMap.put("email", normalizedEmail);
        msgMap.put("code", code);
        try {
            rabbitTemplate.convertAndSend(MAIL_EXCHANGE, MAIL_CODE_ROUTING_KEY, msgMap);
        } catch (Exception mqErr) {
            // 投递失败时回滚验证码与频率锁，避免用户被迫空等 60 秒
            redisUtils.delete(codeKey);
            redisUtils.delete(userRateKey);
            redisUtils.delete(emailRateKey);
            throw new BusinessException(500, "验证码邮件投递失败，请稍后再试");
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void bindProfileEmail(ProfileEmailBindDTO dto) {
        Long currentUserId = StpUtil.getLoginIdAsLong();
        User currentUser = this.getById(currentUserId);
        if (currentUser == null) {
            throw new BusinessException(401, "登录状态已失效，请重新登录");
        }

        String normalizedEmail = dto.getEmail().trim().toLowerCase();
        String inputCode = dto.getCode().trim();

        // 1. 核对 Redis 验证码（校验 userId + email 绑定归属）
        String codeKey = PROFILE_EMAIL_CODE_PREFIX + currentUserId + ":" + normalizedEmail;
        String cachedCode = redisUtils.get(codeKey);
        if (cachedCode == null || !cachedCode.equals(inputCode)) {
            throw new BusinessException(400, "验证码错误或已过期，请重新获取");
        }

        // 2. 落库前二次校验邮箱唯一性，防止并发抢注
        Long occupiedCount = baseMapper.selectCount(new LambdaQueryWrapper<User>()
                .eq(User::getEmail, normalizedEmail)
                .ne(User::getId, currentUserId)
                .eq(User::getIsDeleted, 0));
        if (occupiedCount != null && occupiedCount > 0) {
            throw new BusinessException(400, "该邮箱已被其他账号绑定，请更换其他邮箱");
        }

        // 3. 更新当前用户密保邮箱
        currentUser.setEmail(normalizedEmail);
        currentUser.setUpdateTime(LocalDateTime.now());
        this.updateById(currentUser);

        // 4. 事务提交后销毁验证码，防止二次重放且避免事务回滚误删有效验证码
        TransactionAfterCommitUtils.runAfterCommit(() -> redisUtils.delete(codeKey));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void setupInitialCredentials(SetupCredentialsDTO dto) {
        Long currentUserId = StpUtil.getLoginIdAsLong();
        User currentUser = this.getById(currentUserId);
        if (currentUser == null) {
            throw new BusinessException(401, "登录状态已失效，请重新登录");
        }

        // 仅允许尚未设置本地密码的第三方登录用户调用，已设密码的用户请走原密码校验接口
        if (!Objects.equals(currentUser.getHasPassword(), 0)) {
            throw new BusinessException(400, "当前账号已设置登录密码，请使用「修改密码」功能");
        }

        // 可选修改登录用户名（方便 QQ/GitHub 老用户摆脱长 ID 或随机用户名）
        if (dto.getUsername() != null && !dto.getUsername().trim().isEmpty()) {
            String newUsername = dto.getUsername().trim();
            if (!newUsername.equals(currentUser.getUsername())) {
                Long exists = baseMapper.selectCount(new LambdaQueryWrapper<User>()
                        .eq(User::getUsername, newUsername)
                        .ne(User::getId, currentUserId));
                if (exists != null && exists > 0) {
                    throw new BusinessException(400, "该用户名 \"" + newUsername + "\" 已被占用，请换一个");
                }
                currentUser.setUsername(newUsername);
            }
        }

        currentUser.setPassword(BCrypt.hashpw(dto.getNewPassword().trim(), BCrypt.gensalt()));
        currentUser.setHasPassword(1);
        currentUser.setUpdateTime(LocalDateTime.now());
        this.updateById(currentUser);
    }

    /**
     * 实时查库校验目标用户是否为超级管理员（持有启用的 admin 角色）
     */
    private boolean isSuperAdmin(Long userId) {
        if (userId == null) {
            return false;
        }
        List<String> roleCodes = baseMapper.selectRoleCodesByUserId(userId);
        return roleCodes != null && roleCodes.stream()
                .filter(Objects::nonNull)
                .anyMatch("admin"::equalsIgnoreCase);
    }

    /**
     * 事务提交后强制全端踢下线（容错不抛异常）
     */
    private void forceLogoutAfterCommit(Long userId) {
        TransactionAfterCommitUtils.runAfterCommit(() -> {
            try {
                StpUtil.kickout(userId);
            } catch (Exception e) {
                log.warn("强制踢下线用户会话失败，userId={}", userId, e);
            }
        });
    }
}




