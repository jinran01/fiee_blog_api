package com.fiee.blog.modules.system.model.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 聊天室单条历史消息 VO
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "聊天室历史消息对象")
public class ChatMessageVO {

    @Schema(description = "消息唯一递增主键（用于游标分页与前端去重）")
    private Long id;

    @Schema(description = "发送者用户名/昵称")
    private String username;

    @Schema(description = "文本内容，或语音消息的公网音频 URL")
    private String content;

    @Schema(description = "是否为语音消息：0-文本，1-语音")
    private Integer isAudio;

    @Schema(description = "语音时长（秒），文本消息为 0")
    private Integer duration;

    @Schema(description = "发送时间（格式 yyyy-MM-dd HH:mm:ss）")
    private String createTime;
}
