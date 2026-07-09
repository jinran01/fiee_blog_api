package com.fiee.blog.modules.system.model.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 服务器及运行期 JVM 核心监控数据展示对象 (VO)
 * 完美匹配前端 system/monitor/index.vue 声明的 serverMetrics 响应式结构
 */
@Data
@Schema(description = "服务器及 JVM 监控数据传输模型")
public class SystemMonitorVO {

    // ================== 1. CPU 指标 ==================
    @Schema(description = "当前 CPU 使用率 (%)")
    private Integer cpuUsage;

    @Schema(description = "CPU 核心数")
    private Integer cpuCores;


    // ================== 2. 物理内存 (RAM) 指标 ==================
    @Schema(description = "已用物理内存 (GB)")
    private Double ramUsed;

    @Schema(description = "总物理内存 (GB)")
    private Double ramTotal;


    // ================== 3. JVM 堆内存指标 ==================
    @Schema(description = "JVM 已分配堆内存 (MB)")
    private Long jvmUsed;

    @Schema(description = "JVM 最大允许分配堆内存 (MB)")
    private Long jvmMax;


    // ================== 4. JVM 运行期细粒度审计 ==================
    @Schema(description = "当前活跃线程总数")
    private Integer jvmThreads;

    @Schema(description = "已加载 Class 类总量")
    private Long loadedClasses;

    @Schema(description = "JVM 非堆内存占用 (Metaspace) (MB)")
    private Long nonHeapUsed;

    @Schema(description = "GC 垃圾回收累计次数")
    private Long gcCount;


    // ================== 5. 磁盘分区指标 ==================
    @Schema(description = "系统盘挂载路径")
    private String diskSystemPath;

    @Schema(description = "系统盘可用空间 (GB)")
    private Long diskSystemFree;

    @Schema(description = "系统盘总空间 (GB)")
    private Long diskSystemTotal;

    @Schema(description = "系统盘占用百分比 (%)")
    private Integer diskSystemUsage;

    @Schema(description = "数据盘挂载路径")
    private String diskDataPath;

    @Schema(description = "数据盘可用空间 (GB)")
    private Long diskDataFree;

    @Schema(description = "数据盘总空间 (GB)")
    private Long diskDataTotal;

    @Schema(description = "数据盘占用百分比 (%)")
    private Integer diskDataUsage;


    // ================== 6. 软硬件运行环境 ==================
    @Schema(description = "系统架构")
    private String osArch;

    @Schema(description = "操作系统名称")
    private String osName;

    @Schema(description = "主机 IP 地址")
    private String ip;

    @Schema(description = "Java 运行版本")
    private String jvmVersion;

    @Schema(description = "Spring Boot 框架版本")
    private String springVersion;

    @Schema(description = "系统安全持续在线时间")
    private String uptime;
}