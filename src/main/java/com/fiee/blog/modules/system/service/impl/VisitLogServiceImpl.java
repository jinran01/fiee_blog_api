package com.fiee.blog.modules.system.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.fiee.blog.config.AsyncConfig;
import com.fiee.blog.modules.system.entity.VisitLog;
import com.fiee.blog.modules.system.service.VisitLogService;
import com.fiee.blog.modules.system.mapper.VisitLogMapper;
import com.fiee.blog.utils.RedisUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.concurrent.TimeUnit;

/**
* @author FIEE
* @description 针对表【tb_visit_log(访客记录表)】的数据库操作Service实现
* @createDate 2026-06-28 23:41:12
*/
@Service
public class VisitLogServiceImpl extends ServiceImpl<VisitLogMapper, VisitLog>
    implements VisitLogService{

    @Autowired
    private  RedisUtils redisUtils;


    @Async(AsyncConfig.BLOG_ASYNC_EXECUTOR)
    @Override
    public void saveVisitLogAsync(String ip, String province) {
        //一小时内访问不记录访问次数
        String redisKey = "visit:limit:" + ip;
        // 如果 Redis 中存在该 key，说明该 IP 在短时间内已访问过，直接丢弃，不入库
        if (redisUtils.hasKey(redisKey)) {
            return;
        }
        // 如果不存在，记录访问，并设置过期时间（例如 1小时 内同一 URL 不重复计数）
        redisUtils.set(redisKey, "1", 1, TimeUnit.HOURS);

        VisitLog log = new VisitLog();
        log.setIp(ip);
        log.setProvince(province);
//        log.setUrl(uri);
        log.setCreateTime(LocalDateTime.now());
        baseMapper.insert(log);
    }
}




