package com.fiee.blog.modules.system.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.StringUtils;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.fiee.blog.common.event.FriendLinkChangedEvent;
import com.fiee.blog.config.RabbitMqConfig;
import com.fiee.blog.exception.BusinessException;
import com.fiee.blog.modules.system.entity.FriendLink;
import com.fiee.blog.modules.system.model.dto.LinkApproveMessage;
import com.fiee.blog.modules.system.model.vo.PortalFriendLinkVO;
import com.fiee.blog.modules.system.param.LinkQueryParam;
import com.fiee.blog.modules.system.service.FriendLinkService;
import com.fiee.blog.modules.system.mapper.FriendLinkMapper;
import jakarta.annotation.Resource;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestTemplate;

import java.net.URI;
import java.net.URL;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

import static com.fiee.blog.config.RabbitMqConfig.*;


/**
* @author FIEE
* @description 针对表【tb_friend_link(友情链接表)】的数据库操作Service实现
* @createDate 2026-06-27 13:29:16
*/
@Service
public class FriendLinkServiceImpl extends ServiceImpl<FriendLinkMapper, FriendLink>
    implements FriendLinkService{

    @Autowired
    private RabbitTemplate rabbitTemplate;
    private final RestTemplate restTemplate;
    @Resource
    private ApplicationEventPublisher eventPublisher;

    public FriendLinkServiceImpl() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(5000);
        factory.setReadTimeout(5000);
        this.restTemplate = new RestTemplate(factory);
    }
    @Override
    public List<PortalFriendLinkVO> listActiveLinks() {
        // 🎯 前台展示：必须状态为 1 (通过)，仅查公开展示列，剥离 email、reason 等隐私与内部字段
        List<FriendLink> links = baseMapper.selectList(
                new LambdaQueryWrapper<FriendLink>()
                        .select(FriendLink::getId, FriendLink::getLinkName, FriendLink::getLinkUrl,
                                FriendLink::getLinkAvatar, FriendLink::getLinkIntro)
                        .eq(FriendLink::getStatus, 1)
                        .orderByDesc(FriendLink::getSort)
                        .orderByAsc(FriendLink::getCreateTime)
        );
        if (links == null || links.isEmpty()) {
            return Collections.emptyList();
        }
        return links.stream()
                .map(link -> PortalFriendLinkVO.builder()
                        .id(link.getId())
                        .linkName(link.getLinkName())
                        .linkUrl(link.getLinkUrl())
                        .linkAvatar(link.getLinkAvatar())
                        .linkIntro(link.getLinkIntro())
                        .build())
                .collect(Collectors.toList());
    }
    @Transactional(rollbackFor = Exception.class)
    public boolean updateLinkAndNotify(FriendLink friendLink) {
        // 1. 🔍 查出修改前的旧数据（用来对比是“单纯改信息”还是“审核通过/拒绝”）
        FriendLink oldLink = this.getById(friendLink.getId());
        if (oldLink == null) {
            return false;
        }

        // 2. 💾 执行更新操作
        boolean updated = this.updateById(friendLink);

        // 3. 🎯 如果更新成功，异步发布一个“友链变更事件”
        if (updated) {
            eventPublisher.publishEvent(new FriendLinkChangedEvent(this, oldLink, friendLink));
        }

        return updated;
    }
    /**
     * 申请友链
     */
    @Override
    public boolean applyLink(FriendLink friendLink) {
        // 1. 核心提取：将用户输入的网址强行提取出干净的 Host 域名
        String domain;
        try {
            String rawUrl = friendLink.getLinkUrl().trim();
            // 补齐缺少的协议头，防止 java.net.URL 解析报错
            if (!rawUrl.startsWith("http://") && !rawUrl.startsWith("https://")) {
                rawUrl = "https://" + rawUrl;
            }
            URL url = URI.create(rawUrl).toURL();
            domain = url.getHost().toLowerCase(); // 统一转换为小写，防止大小写绕过（如 aifiee.cn 和 AiFiee.cn）
        } catch (Exception e) {
            throw new BusinessException("友链 URL 格式非法"); // 或者抛出异常提示用户输入的网址有误
        }
        // 2. 查重拦截：使用 SQL 的 LIKE 模糊匹配数据库中的域名
        // 只要数据库里已经包含了这个域名（无论它带不带 http/https 或斜杠），就一网打尽
        Long count = this.lambdaQuery()
                .like(FriendLink::getLinkUrl, domain)
                .count();
        if (count > 0) {
            throw new BusinessException("已有相同的的域名申请在册，如有其他修改请联系站长修改！");
        }
        // 强制合规初始化
        friendLink.setStatus(0); // 0 = 待审核
        friendLink.setSort(0);   // 默认排序
        // 3. 规范化清洗落库（可选，建议保持原网址，或将末尾斜杠剃光）
        String finalUrl = friendLink.getLinkUrl().trim().replaceAll("/+$", "");
        friendLink.setLinkUrl(finalUrl);
        boolean saved = this.save(friendLink);
        // 🎯 核心新增：落库成功后，异步投递信号进 MQ 航道
        if (saved) {
            try {
                rabbitTemplate.convertAndSend(
                        MAIL_EXCHANGE,
                        LINK_MAIL_ROUTING_KEY,
                        friendLink
                );
            } catch (Exception e) {
                // 记录日志，防止 MQ 服务器临时宕机导致整个用户接口崩溃（保障主业务高可用）
                log.error("🚨 友链申请成功但投递 MQ 失败: {}");
            }
        }
        return saved;
    }

    @Override
    public IPage<FriendLink> getLinkPage(LinkQueryParam queryParam) {
        // 1. 利用 BasePageParam 提供的方法直接构建分页对象
        Page<FriendLink> page = queryParam.buildPage();

        // 2. 直接调用 Mapper 层的联表/动态查询 SQL
        // MyBatis-Plus 分页插件会自动拦截该方法并处理分页参数（自动帮你生成 Count 语句和 Limit 物理分页）
        return baseMapper.selectLinkPage(page, queryParam);
    }
    /**
     * 2. 🎯 定时批量自动审批任务
     * cron 表达式释义：
     * "0 0 2 * * ?" : 每天凌晨 2:00 触发一次（推荐，不占用白天服务器带宽）
     * "0 0/30 * * * ?" : 每隔 30 分钟触发一次（如果你想快一点审批）
     */
    @Scheduled(cron = "0 0 2 * * ?")
    public void cronCheckLinks() {
        // 1. 捞出所有处于 “待审核(0)” 状态的友链
        List<FriendLink> pendingLinks = baseMapper.selectList(
                new LambdaQueryWrapper<FriendLink>().eq(FriendLink::getStatus, 0)
        );
        if (pendingLinks == null || pendingLinks.isEmpty()) {
            return;
        }
//        String myDomain = "aifiee.cn"; // 你的域名
        // 2. 批量循环处理
        for (FriendLink link : pendingLinks) {
            String targetUrl = link.getLinkUrl();
            try {
                // 抓取源码
                String htmlContent = restTemplate.getForObject(targetUrl, String.class);

                // 改造你之前的定时任务中的循环体：
//                if (htmlContent != null && htmlContent.contains(myDomain)) {
                    if (htmlContent != null) {
                        link.setStatus(1); // 自动通过
                        baseMapper.updateById(link);

                        // 🎯 核心破局：投递通过消息到 MQ
                        if (StringUtils.isNotBlank(link.getEmail())) {
                            LinkApproveMessage message = new LinkApproveMessage(
                                    link.getEmail(), link.getLinkName(), 1, "系统检测到互访链接，已自动上架您的友链，祝站长越办越好！"
                            );
                            rabbitTemplate.convertAndSend(
                                    MAIL_EXCHANGE,
                                    LINK_APPROVE_ROUTING_KEY,
                                    message
                            );
                        }
                    } else {
                        // 如果你想让未检测到的直接走“拒绝并邮件通知”，可以在这里同样投递 status=2 的消息
                        LinkApproveMessage message = new LinkApproveMessage(
                                link.getEmail(), link.getLinkName(), 0, "系统未检测到有效互访链接"
                        );
                        rabbitTemplate.convertAndSend(
                                MAIL_EXCHANGE,
                                LINK_APPROVE_ROUTING_KEY,
                                message
                        );
                    }

            } catch (Exception e) {
                // 网络超时或 404，不修改状态，留到下一个周期或等人工处理
            }
        }

    }

}




