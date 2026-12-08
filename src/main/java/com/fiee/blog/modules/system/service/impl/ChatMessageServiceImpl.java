package com.fiee.blog.modules.system.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.fiee.blog.modules.system.entity.ChatMessage;
import com.fiee.blog.modules.system.mapper.ChatMessageMapper;
import com.fiee.blog.modules.system.model.vo.ChatHistoryPageVO;
import com.fiee.blog.modules.system.model.vo.ChatMessageVO;
import com.fiee.blog.modules.system.service.ChatMessageService;
import org.springframework.stereotype.Service;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

/**
 * @author FIEE
 * @description 针对表【tb_chat_message(公共矩阵聊天记录表)】的数据库操作Service实现
 */
@Service
public class ChatMessageServiceImpl extends ServiceImpl<ChatMessageMapper, ChatMessage>
        implements ChatMessageService {

    private static final int DEFAULT_PAGE_SIZE = 20;
    private static final int MAX_PAGE_SIZE = 50;
    private static final DateTimeFormatter DATETIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final ZoneId CHINA_ZONE = ZoneId.of("Asia/Shanghai");

    @Override
    public ChatHistoryPageVO getHistoryPage(Long beforeId, Integer size) {
        // 1. 参数范围保护：限制在 1 ~ 50 条，防止恶意传大值拖垮内存
        int limit = Math.min(Math.max(size == null ? DEFAULT_PAGE_SIZE : size, 1), MAX_PAGE_SIZE);

        // 2. 游标查询：直接命中主键 id 索引，按 id DESC 多查 1 条以判断是否还有更早历史
        LambdaQueryWrapper<ChatMessage> wrapper = new LambdaQueryWrapper<>();
        if (beforeId != null) {
            wrapper.lt(ChatMessage::getId, beforeId);
        }
        wrapper.orderByDesc(ChatMessage::getId)
                .last("LIMIT " + (limit + 1));

        List<ChatMessage> rawList = this.list(wrapper);
        if (rawList == null || rawList.isEmpty()) {
            return ChatHistoryPageVO.builder()
                    .records(Collections.emptyList())
                    .hasMore(false)
                    .nextBeforeId(null)
                    .build();
        }

        // 3. 判断是否有更早消息并截取本页实际条数
        boolean hasMore = rawList.size() > limit;
        List<ChatMessage> pageList = hasMore ? new ArrayList<>(rawList.subList(0, limit)) : new ArrayList<>(rawList);

        // 4. 反转列表为时间正序（id ASC，旧消息在前、新消息在后）
        Collections.reverse(pageList);

        // 5. 转换为 VO 并计算下一页游标 nextBeforeId（即当前页最早一条记录的 id）
        List<ChatMessageVO> records = pageList.stream()
                .map(this::convertToVO)
                .collect(Collectors.toList());
        Long nextBeforeId = (hasMore && !records.isEmpty()) ? records.get(0).getId() : null;

        return ChatHistoryPageVO.builder()
                .records(records)
                .hasMore(hasMore)
                .nextBeforeId(nextBeforeId)
                .build();
    }

    private ChatMessageVO convertToVO(ChatMessage msg) {
        String formattedTime = msg.getCreateTime() != null
                ? msg.getCreateTime().toInstant().atZone(CHINA_ZONE).format(DATETIME_FORMATTER)
                : null;
        return ChatMessageVO.builder()
                .id(msg.getId())
                .username(msg.getUsername())
                .content(msg.getContent())
                .isAudio(msg.getIsAudio())
                .duration(msg.getDuration())
                .createTime(formattedTime)
                .build();
    }
}
