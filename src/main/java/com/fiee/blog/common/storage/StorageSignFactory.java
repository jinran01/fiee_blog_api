package com.fiee.blog.common.storage;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class StorageSignFactory {

    // 🎯 动态注入 application.yaml 中配置的激活厂商类型
    @Value("${storage.type}")
    private String defaultStorageType;

    private final Map<String, StorageSignStrategy> strategyMap = new ConcurrentHashMap<>();

    // 构造注入：Spring 自动将容器中所有的 StorageSignStrategy 实现类收集进来
    public StorageSignFactory(List<StorageSignStrategy> strategies) {
        strategies.forEach(strategy -> strategyMap.put(strategy.getStorageType().toUpperCase(), strategy));
    }

    /**
     * 工厂核心路由：无参调用，自动获取配置文件中 active 的存储策略类
     */
    public StorageSignStrategy getStrategy() {
        if (defaultStorageType == null || defaultStorageType.isEmpty()) {
            throw new IllegalArgumentException("❌ 核心致命错误：application.yaml 中未配置 storage.type 项！");
        }
        StorageSignStrategy strategy = strategyMap.get(defaultStorageType.toUpperCase());
        if (strategy == null) {
            throw new IllegalArgumentException("❌ 未找到对应的存储策略，不支持的厂商标识: " + defaultStorageType);
        }
        return strategy;
    }
}