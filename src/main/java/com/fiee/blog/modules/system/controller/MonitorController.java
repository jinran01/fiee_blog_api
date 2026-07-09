package com.fiee.blog.modules.system.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.fiee.blog.common.annotation.AccessLimit;
import com.fiee.blog.common.annotation.Log;
import com.fiee.blog.common.result.Result;
import com.fiee.blog.modules.system.model.vo.SystemMonitorVO;
import com.fiee.blog.modules.system.service.MonitorService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 运行期系统监控控制器
 * 🎯 与前端 monitor.js API 以及 monitor/index.vue 完美对接
 */
@Tag(name = "运行期系统监控", description = "提供服务器硬件负荷、JVM 核心堆审计及 GC 垃圾回收指令下发服务")
@RestController
@RequestMapping("/api/v1/sys/monitor")
public class MonitorController {

    @Resource
    private MonitorService monitorService;


    @Operation(summary = "拉取全量物理监控度量衡数据", description = "实时获取底层 CPU 负载、虚拟机内存分配、操作系统环境以及服务器的磁盘挂载占比")
    @GetMapping("/data")
    public Result<SystemMonitorVO> getSystemMetrics() {
        return Result.success(monitorService.getSystemMetrics());
    }

    @AccessLimit(maxCount = 2, seconds = 60)
    @Log("执行垃圾回收(GC)")
    @Operation(summary = "强制触发后端 JVM 内存清算回收 (System.gc)", description = "高危命令操作，执行后会在日志产生安全审计，释放 JVM 的堆空间")
    @PostMapping("/gc")
    public Result<Void> triggerGarbageCollection() {
        monitorService.triggerGarbageCollection();
        return Result.success();
    }
}