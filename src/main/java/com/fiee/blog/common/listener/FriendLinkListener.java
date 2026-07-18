package com.fiee.blog.common.listener;


import com.fiee.blog.common.event.FriendLinkChangedEvent;
import com.fiee.blog.config.RabbitMqConfig;
import com.fiee.blog.modules.system.entity.FriendLink;
import com.fiee.blog.modules.system.model.dto.LinkApproveMessage;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

import static com.fiee.blog.config.RabbitMqConfig.LINK_MAIL_ROUTING_KEY;
import static com.fiee.blog.config.RabbitMqConfig.MAIL_EXCHANGE;

@Component
public class FriendLinkListener {

    @Autowired
    private RabbitTemplate rabbitTemplate;

    @Async // 🎯 声明为异步方法，发邮件不卡管理员界面
    @EventListener
    public void onFriendLinkChanged(FriendLinkChangedEvent event) {
        FriendLink oldLink = event.getOldLink();
        FriendLink newLink = event.getNewLink();

        String targetEmail = newLink.getEmail(); // 申请友链用户的邮箱
        if (targetEmail == null || targetEmail.isEmpty()) {
            return; 
        }

        // 💡 状态定义假定：0-待审核，1-通过，2-拒绝
        // 🎯 情况一：处理“审核”逻辑（状态发生了改变）
        if (!oldLink.getStatus().equals(newLink.getStatus())) {
            if (newLink.getStatus() == 1) {
                LinkApproveMessage message = new LinkApproveMessage(
                        targetEmail, newLink.getLinkName(), 1, "系统检测到互访链接，已自动上架您的友链，祝站长越办越好！"
                );
                rabbitTemplate.convertAndSend(
                        MAIL_EXCHANGE,
                        LINK_MAIL_ROUTING_KEY,
                        message
                );
            } else if (newLink.getStatus() == 2) {
                LinkApproveMessage message = new LinkApproveMessage(
                        targetEmail, newLink.getLinkName(), 2, "抱歉，您的友链申请未通过。原因可能是网站无法访问或内容不符，欢迎调整后重新提交。"
                );
                rabbitTemplate.convertAndSend(
                        MAIL_EXCHANGE,
                        LINK_MAIL_ROUTING_KEY,
                        message
                );
            }
            return; // 审核邮件发完直接拦截，不走下面修改信息的邮件
        }
        //情况二：处理“单纯修改信息”逻辑（状态没变，但其他内容变了）
        LinkApproveMessage message = new LinkApproveMessage(
                targetEmail, newLink.getLinkName(), 3, "提示：管理员已同步优化了您在本站的友链展示信息，请知悉。如有疑问请及时联系我们。"
        );
        rabbitTemplate.convertAndSend(
                MAIL_EXCHANGE,
                LINK_MAIL_ROUTING_KEY,
                message
        );
    }


}