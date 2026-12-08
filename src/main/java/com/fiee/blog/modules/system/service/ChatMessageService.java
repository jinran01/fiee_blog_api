package com.fiee.blog.modules.system.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.fiee.blog.modules.system.entity.ChatMessage;
import com.fiee.blog.modules.system.model.vo.ChatHistoryPageVO;

/**
 * @author FIEE
 * @description 针对表【tb_chat_message(公共矩阵聊天记录表)】的数据库操作Service
 */
public interface ChatMessageService extends IService<ChatMessage> {

    /**
     * 基于 beforeId 游标分页查询聊天室历史消息
     *
     * @param beforeId 游标 ID（为空查最新一页；非空查 id < beforeId 的更早消息）
     * @param size     每页条数（默认 20，限制范围 1 ~ 50）
     * @return 游标分页响应（records 按 id ASC 正序排列）
     */
    ChatHistoryPageVO getHistoryPage(Long beforeId, Integer size);
}
