package com.fiee.blog.modules.article.controller;


import com.baomidou.mybatisplus.core.metadata.IPage;
import com.fiee.blog.common.annotation.AccessLimit;
import com.fiee.blog.common.annotation.Log;
import com.fiee.blog.common.result.Result;
import com.fiee.blog.modules.article.entity.Message;
import com.fiee.blog.modules.article.model.dto.MessageAuditDTO;
import com.fiee.blog.modules.article.model.dto.MessageDTO;
import com.fiee.blog.modules.article.param.MessageQueryParams;
import com.fiee.blog.modules.article.service.MessageService;
import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;


@Slf4j
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class MessageController {
    @Autowired
    private final MessageService messageService;


    /************************************************* 后台 *********************************************/
    /**
     * 📡 1. 后台管理：条件分页审计留言列表
     * 鉴权拦截器会自动校验 Token，此处可额外配合你的特权拦截器（如 Sa-Token 的 @SaCheckRole("ADMIN")）
     */
    @Operation(summary = "后台查询留言列表")
    @GetMapping("/message/page")
    public Result<IPage<Message>> getMessagePage(MessageQueryParams messageQueryParams) {
        IPage<Message> page = messageService.getMessagePage(messageQueryParams);
        return Result.success(page);
    }

    /**
     * 💥 2. 后台管理：批量/单条物理熔断粉碎信号
     * 统一接收一个 ID 集合，实现单条与多选批量湮灭的逻辑闭环
     */
    @AccessLimit(seconds = 60, maxCount = 3)
    @Log(value = "删除留言")
    @Operation(summary = "后台删除留言")
    @DeleteMapping("/message/delete")
    public Result<Boolean> deleteMessagesBatch(@RequestBody List<Long> ids) {
        boolean success = messageService.removeMessagesBatch(ids);
        return success ? Result.success(true) : Result.fail("部分信号节点湮灭失败，持久层抛出异常");
    }
    /**
     * 💥 3. 后台管理：审核留言（兼容单条 id 与批量 ids）
     */
    @AccessLimit(seconds = 60, maxCount = 20)
    @Log(value = "后台审核留言")
    @Operation(summary = "后台审核留言", description = "支持单条 id 或批量 ids 切换状态(0-显示/通过, 1-隐藏/拒绝)")
    @PostMapping("/message/status")
    public Result<Boolean> changeMessagesStatus(@Validated @RequestBody MessageAuditDTO auditDTO) {
        messageService.updateStatus(auditDTO);
        return Result.success(true);
    }

    /*************************************************前台*********************************************/
    /**
     * 1. 广播发射新留言 (需要鉴权拦截)
     * 拦截器或Security会自动从 Header [Authorization] 中解析出登录人身份
     */
    @Log("发送留言")
    @Operation(summary = "前台发送留言")
    @AccessLimit(seconds =  60, maxCount = 3)
    @PostMapping("/message/launch")
    public Result<Boolean> launchMessage(@RequestBody MessageDTO messageDTO) {

        boolean success = messageService.saveMessage(messageDTO);
        return success ? Result.success(true) : Result.fail("信号部署失败，节点抛出异常");
    }

    /**
     * 2. 公开访问：拉取主全息屏幕弹幕流列表 (最新100条缓存)
     */
    @Operation(summary = "前台获取留言信息")
    @AccessLimit(seconds =  60, maxCount = 3)
    @GetMapping("/public/message/list")
    public Result<List<Message>> getBoardList() {
        List<Message> list = messageService.getRecentBarrages();
        return Result.success(list);
    }
}