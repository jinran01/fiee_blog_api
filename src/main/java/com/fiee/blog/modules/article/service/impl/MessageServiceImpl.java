package com.fiee.blog.modules.article.service.impl;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.fiee.blog.exception.BusinessException;
import com.fiee.blog.modules.article.entity.Message;
import com.fiee.blog.modules.article.entity.Tag;
import com.fiee.blog.modules.article.mapper.MessageMapper;
import com.fiee.blog.modules.article.model.dto.MessageAuditDTO;
import com.fiee.blog.modules.article.model.dto.MessageDTO;
import com.fiee.blog.modules.article.param.MessageQueryParams;
import com.fiee.blog.modules.article.service.MessageService;
import com.fiee.blog.modules.system.entity.Role;
import com.fiee.blog.modules.system.entity.User;
import com.fiee.blog.modules.system.service.UserService;
import com.fiee.blog.utils.TransactionAfterCommitUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.fiee.blog.utils.RedisUtils;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class MessageServiceImpl extends ServiceImpl<MessageMapper, Message> implements MessageService {

    @Autowired
    private UserService userService;
    @Autowired
    private RedisUtils redisUtils;

    private static final String CACHE_KEY = "blog:message:board";

    @Override
    public boolean saveMessage(MessageDTO dto) {
        String loginId = StpUtil.getLoginId().toString();
        // 🛑 高并发防刷：限制单一用户 3 秒内只能发射一次信号
//        String lockKey = "blog:message:limit:" + loginId;
//        redisUtils.set(lockKey, "1", 3, TimeUnit.SECONDS);
//        if (redisUtils.get(lockKey).equals("1") || redisUtils.get(lockKey) == null) {
//            return Result.fail(429, "⚠️ 信号发射过载：全息多轨道冷却中，请稍后再试。");
//        }

        User user = userService.getById(Long.valueOf(loginId));
        Message message = new Message();
        message.setUserId(Long.valueOf(loginId));
        message.setNickname(user.getNickname());
        message.setAvatar(user.getAvatar());
        message.setContent(dto.getContent().trim());

        boolean saved = this.save(message);
        if (saved) {
            // 异步或直接清除大厅弹幕缓存，让下一个刷新请求强制复水最新数据
            redisUtils.delete(CACHE_KEY);
        }
        return saved;
    }

    @Override
    public List<Message> getRecentBarrages() {
        try {
            // 1. 尝试从 Redis 缓存线槽拉取
            List<Message> message = redisUtils.get(CACHE_KEY);
            if (message != null && !message.isEmpty()) {
                return message;
            } else {
                // 2. 缓存未击中，深入持久层捞取最新的 100 条弹幕
                List<Message> messages = this.list(new LambdaQueryWrapper<Message>()
                                .eq(Message::getStatus, 0)
                        .orderByDesc(Message::getCreateTime)
                        .last("LIMIT 100"));

                // 倒序排列，方便前端动画引擎按时间轴从左往右或者随机出生
                Collections.reverse(messages);

                // 3. 将结果流同步持久化至 Redis 并设置 5 分钟安全过期，防止雪崩
                redisUtils.set(CACHE_KEY, messages, 5, TimeUnit.MINUTES);
                return messages;
            }

        } catch (Exception e) {
            log.error("全息留言链路解算异常", e);
            return Collections.emptyList();
        }
    }


    /*********************************************后台****************************************************/
    @Override
    public IPage<Message> getMessagePage(MessageQueryParams queryParams) {
        // 1. 利用基类 BasePageParam 提供的方法快速生成 MyBatis-Plus 物理分页拦截对象
        Page<Message> page = queryParams.buildPage();

        LambdaQueryWrapper<Message> wrapper = new LambdaQueryWrapper<>();
        if (queryParams.getContent() != null && !queryParams.getContent().trim().isEmpty()) {
            wrapper.like(Message::getContent, queryParams.getContent().trim());
        }
        if (queryParams.getNickname() != null && !queryParams.getNickname().trim().isEmpty()) {
            wrapper.like(Message::getNickname, queryParams.getNickname().trim());
        }
        if (queryParams.getStatus() != null) {
            wrapper.eq(Message::getStatus, queryParams.getStatus());
        }
        wrapper.orderByDesc(Message::getCreateTime);
        return this.page(page, wrapper);
    }

    @Override
    public boolean removeMessagesBatch(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return false;
        }
        // 1. 从 MySQL 关系型数据库中物理擦除节点
        boolean removed = this.removeByIds(ids);

        if (removed) {
            // 2. 💥 核心联动：调用你写的分布式缓存清理，瞬间熔断前台大厅弹幕流
            try {
                redisUtils.delete(CACHE_KEY); //
                log.info("📡 [审计控制台]：成功物理粉碎 {} 条违规留言信号，已执行全局 Redis 缓存刷新。", ids.size());
            } catch (Exception e) {
                log.error("🚨 留言板缓存同步刷新失败", e);
            }
        }

        return removed;
    }

    /**
     * 审核留言（兼容单条 id 与批量 ids；0-显示/通过，1-隐藏/拒绝）
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateStatus(MessageAuditDTO auditDTO) {
        if (auditDTO == null || (!Objects.equals(auditDTO.getStatus(), 0) && !Objects.equals(auditDTO.getStatus(), 1))) {
            throw new BusinessException(400, "非法留言状态：仅支持 0(显示) 或 1(隐藏)");
        }

        List<Long> targetIds = new ArrayList<>();
        if (auditDTO.getId() != null) {
            targetIds.add(auditDTO.getId());
        }
        if (auditDTO.getIds() != null && !auditDTO.getIds().isEmpty()) {
            auditDTO.getIds().stream()
                    .filter(Objects::nonNull)
                    .forEach(targetIds::add);
        }
        targetIds = targetIds.stream().distinct().collect(Collectors.toList());
        if (targetIds.isEmpty()) {
            throw new BusinessException(400, "请选择要审核的留言");
        }

        this.update(new LambdaUpdateWrapper<Message>()
                .in(Message::getId, targetIds)
                .set(Message::getStatus, auditDTO.getStatus()));

        // 事务提交后再刷新前台弹幕缓存，避免并发读回填旧数据
        TransactionAfterCommitUtils.runAfterCommit(() -> redisUtils.delete(CACHE_KEY));
    }
}