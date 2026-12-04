package com.fiee.blog.modules.article.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.fiee.blog.modules.article.entity.Message;
import com.baomidou.mybatisplus.extension.service.IService;
import com.fiee.blog.modules.article.model.dto.MessageAuditDTO;
import com.fiee.blog.modules.article.model.dto.MessageDTO;
import com.fiee.blog.modules.article.param.MessageQueryParams;

import java.util.List;

/**
* @author FIEE
* @description 针对表【tb_message(全息留声留言板数据表)】的数据库操作Service
* @createDate 2026-06-20 10:49:00
*/
public interface MessageService extends IService<Message> {
    boolean saveMessage(MessageDTO dto);
    List<Message> getRecentBarrages();

    //后台
    IPage<Message> getMessagePage(MessageQueryParams queryParams);
    boolean removeMessagesBatch(List<Long> ids);
    void updateStatus(MessageAuditDTO auditDTO);

}
