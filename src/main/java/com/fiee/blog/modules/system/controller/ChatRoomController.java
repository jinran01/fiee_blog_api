package com.fiee.blog.modules.system.controller;



import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fiee.blog.common.result.Result;
import com.fiee.blog.modules.system.entity.ChatMessage;
import com.fiee.blog.modules.system.service.ChatMessageService;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/chat")
public class ChatRoomController {
    @Autowired
    private ChatMessageService chatMessageService;

    @Operation(summary = "获取聊天历史记录")
    @GetMapping("/history")
    public Result<List<ChatMessage>> history(){
        LambdaQueryWrapper<ChatMessage> queryWrapper = new LambdaQueryWrapper<>();
        queryWrapper.orderByDesc(ChatMessage::getCreateTime).last("limit 50");
        List<ChatMessage> chatMessages = chatMessageService.list(queryWrapper);
        java.util.Collections.reverse(chatMessages);
        return Result.success(chatMessages);
    }
}
