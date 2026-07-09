package com.fiee.blog.modules.system.service;


import com.fiee.blog.modules.system.model.vo.SystemMonitorVO;

/**
 * 运行期系统监控服务接口
 */
public interface MonitorService {

    /**
     * 实时采集服务器及 JVM 的各项物理运行参数
     *
     * @return 包含全量监控度量衡的 VO 对象
     */
    SystemMonitorVO getSystemMetrics();

    /**
     * 强行触发后端 JVM 执行 Garbage Collection (垃圾回收)
     */
    void triggerGarbageCollection();
}