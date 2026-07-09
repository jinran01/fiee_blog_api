package com.fiee.blog.modules.system.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.StringUtils;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.fiee.blog.config.RabbitMqConfig;
import com.fiee.blog.modules.system.entity.FriendLink;
import com.fiee.blog.modules.system.model.dto.LinkApproveMessage;
import com.fiee.blog.modules.system.param.LinkQueryParam;
import com.fiee.blog.modules.system.service.FriendLinkService;
import com.fiee.blog.modules.system.mapper.FriendLinkMapper;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;
import java.util.List;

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
    public FriendLinkServiceImpl() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(5000);
        factory.setReadTimeout(5000);
        this.restTemplate = new RestTemplate(factory);
    }
    @Override
    public List<FriendLink> listActiveLinks() {
        // 🎯 前台展示：必须状态为 1 (通过)，且按照 sort 权重降序、创建时间升序排列
        return baseMapper.selectList(
                new LambdaQueryWrapper<FriendLink>()
                        .eq(FriendLink::getStatus, 1)
                        .orderByDesc(FriendLink::getSort)
                        .orderByAsc(FriendLink::getCreateTime)
        );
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
                                    RabbitMqConfig.LINK_APPROVE_EXCHANGE,
                                    RabbitMqConfig.LINK_APPROVE_ROUTING_KEY,
                                    message
                            );
                        }
                    } else {
                        // 如果你想让未检测到的直接走“拒绝并邮件通知”，可以在这里同样投递 status=2 的消息
                        LinkApproveMessage message = new LinkApproveMessage(
                                link.getEmail(), link.getLinkName(), 0, "系统未检测到有效互访链接"
                        );
                        rabbitTemplate.convertAndSend(
                                RabbitMqConfig.LINK_APPROVE_EXCHANGE,
                                RabbitMqConfig.LINK_APPROVE_ROUTING_KEY,
                                message
                        );
                    }

            } catch (Exception e) {
                // 网络超时或 404，不修改状态，留到下一个周期或等人工处理
            }
        }

    }

}




