package com.fiee.blog.modules.system.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.fiee.blog.common.annotation.AccessLimit;
import com.fiee.blog.common.annotation.Log;
import com.fiee.blog.common.result.Result;
import com.fiee.blog.modules.system.entity.SysLog;
import com.fiee.blog.modules.system.param.SysLogQueryParam;
import com.fiee.blog.modules.system.service.SysLogService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 系统日志管理 API 
 * 注意：通常不在此 Controller 上加 @Log 注解，防止生成无限循环的“日志记录自身”动作
 */
@Tag(name = "系统日志管理", description = "操作日志的分页、检索、批量删除及一键清空接口")
@RestController
@RequestMapping("/api/v1/sys/log")
public class SysLogController {

    @Resource
    private SysLogService sysLogService;

    @Operation(summary = "分页获取系统操作日志", description = "返回原生的 IPage 结构 (records, total, current, size)")
    @GetMapping("/list")
    public Result<IPage<SysLog>> getLogPage(SysLogQueryParam queryParam) {
        // 完美匹配前端剥离 data 层的习惯，直接将 IPage 返回，无需 PageUtils 工具类转接
        return Result.success(sysLogService.getLogPage(queryParam));
    }

    @AccessLimit(maxCount = 3, seconds = 60)
    @Log(value = "批量删除系统操作日志")
    @Operation(summary = "批量删除系统操作日志", description = "根据 ID 集合批量移除无用的审计日志")
    @DeleteMapping("/delete")
    public Result<Void> deleteBatchByIds(
            @Parameter(description = "待删除日志的 ID 集合") @RequestBody List<Long> ids) {
        sysLogService.deleteBatchByIds(ids);
        return Result.success();
    }

    @AccessLimit(maxCount = 1, seconds = 60)
    @Log(value = "一键清空操作日志")
    @Operation(summary = "一键清空操作日志", description = "清空系统操作日志表中的全部历史记录 (高危操作)")
    @DeleteMapping("/clean")
    public Result<Void> cleanAllLogs() {
        sysLogService.cleanAllLogs();
        return Result.success();
    }
}