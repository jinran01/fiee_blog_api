package com.fiee.blog.modules.system.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.fiee.blog.modules.system.entity.ChatMessage;
import com.fiee.blog.modules.system.service.ChatMessageService;
import com.fiee.blog.modules.system.mapper.ChatMessageMapper;
import org.springframework.stereotype.Service;

/**
* @author FIEE
* @description 针对表【tb_chat_message(公共矩阵聊天记录表)】的数据库操作Service实现
* @createDate 2026-06-21 17:38:50
*/
@Service
public class ChatMessageServiceImpl extends ServiceImpl<ChatMessageMapper, ChatMessage>
    implements ChatMessageService{

}




