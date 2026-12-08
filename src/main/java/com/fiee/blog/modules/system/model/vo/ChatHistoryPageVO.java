package com.fiee.blog.modules.system.model.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * 聊天室历史消息游标分页响应 VO
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "聊天室历史消息游标分页响应")
public class ChatHistoryPageVO {

    @Schema(description = "本次返回的消息列表（按时间正序 id ASC 排列，旧消息在前、新消息在后）")
    private List<ChatMessageVO> records;

    @Schema(description = "是否还有更早的历史消息")
    private Boolean hasMore;

    @Schema(description = "下一页游标值（即 records[0].id；无更多数据或 records 为空时为 null）")
    private Long nextBeforeId;
}
