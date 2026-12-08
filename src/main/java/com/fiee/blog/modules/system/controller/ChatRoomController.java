package com.fiee.blog.modules.system.controller;

import com.fiee.blog.common.result.Result;
import com.fiee.blog.modules.system.model.vo.ChatHistoryPageVO;
import com.fiee.blog.modules.system.service.ChatMessageService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "公共聊天室", description = "聊天室历史消息游标分页接口")
@RestController
@RequestMapping("/api/v1/chat")
public class ChatRoomController {

    @Autowired
    private ChatMessageService chatMessageService;

    @Operation(summary = "获取聊天历史记录（游标分页）", description = "首次进入不传 beforeId 返回最新一页；向上滚动懒加载传最早一条消息的 id")
    @GetMapping("/history")
    public Result<ChatHistoryPageVO> history(
            @Parameter(description = "游标 ID，查询 id < beforeId 的更早消息")
            @RequestParam(value = "beforeId", required = false) Long beforeId,
            @Parameter(description = "每次拉取条数，默认 20，范围 1~50")
            @RequestParam(value = "size", required = false) Integer size) {
        return Result.success(chatMessageService.getHistoryPage(beforeId, size));
    }
}
