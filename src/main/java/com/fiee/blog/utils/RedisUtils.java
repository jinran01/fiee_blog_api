package com.fiee.blog.utils;

import jakarta.annotation.Resource;
import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/**
 * Redis 高频分布式操作工具类
 * 100% 完整体：支持 String, Hash, Set, ZSet, SCAN, Lua 原子脚本及轻量级分布式锁
 */
@Component
public class RedisUtils {

    /**
     * 分布式锁安全释放脚本（Lua 保证“校验归属 + 删除锁”的原子性）：
     * 仅当当前锁的值等于传入的 token（即锁仍归本节点持有）时才执行 DEL，
     * 防止任务超时锁自动过期后，误删掉其他实例刚抢到的新锁。
     */
    private static final DefaultRedisScript<Long> UNLOCK_SCRIPT;

    static {
        UNLOCK_SCRIPT = new DefaultRedisScript<>();
        UNLOCK_SCRIPT.setResultType(Long.class);
        UNLOCK_SCRIPT.setScriptText(
                "if redis.call('GET', KEYS[1]) == ARGV[1] then " +
                "    return redis.call('DEL', KEYS[1]) " +
                "else " +
                "    return 0 " +
                "end"
        );
    }

    @Resource
    private RedisTemplate<String, Object> redisTemplate;

    /**
     * 纯字符串模板：用于 Lua 脚本参数传递、SCAN 扫键与分布式锁，
     * 避免 Jackson 序列化给字符串/数字附加引号或 @class 导致 Lua tonumber/比较失败。
     */
    @Resource
    private StringRedisTemplate stringRedisTemplate;

    // ================== 🔌 1. 全局公用基准键槽操作 ==================

    /**
     * 删除单个对象
     */
    public Boolean delete(String key) {
        return redisTemplate.delete(key);
    }

    /**
     * 删除集合对象
     */
    public Long delete(Collection<String> keys) {
        return redisTemplate.delete(keys);
    }

    /**
     * 检查 Key 是否存在
     */
    public Boolean hasKey(String key) {
        return redisTemplate.hasKey(key);
    }

    /**
     * 设置过期时间
     */
    public Boolean expire(String key, long timeout, TimeUnit unit) {
        return redisTemplate.expire(key, timeout, unit);
    }

    /**
     * 获取过期时间 (秒)
     */
    public Long getExpire(String key) {
        return redisTemplate.getExpire(key, TimeUnit.SECONDS);
    }


    // ================== 🗂️ 2. String (字符串线槽) 核心原子操作 ==================

    /**
     * 写入普通缓存
     */
    public void set(String key, Object value) {
        redisTemplate.opsForValue().set(key, value);
    }

    /**
     * 写入缓存并设置过期时间 (防分布式雪崩、限流冷却)
     */
    public void set(String key, Object value, long timeout, TimeUnit unit) {
        redisTemplate.opsForValue().set(key, value, timeout, unit);
    }

    /**
     * 🎯 原子初始化写入：仅当 Key 不存在时才写入（不设 TTL，适用于文章阅读量等持久化计数初始化）
     * 防止高并发首次读取时多个请求互相覆盖计数基数。
     */
    public Boolean setIfAbsent(String key, Object value) {
        return redisTemplate.opsForValue().setIfAbsent(key, value);
    }

    /**
     * 🎯 分布式锁/防高并发刷屏核心：只有当 Key 不存在时才写入
     * 用于拦截并发流，如：3秒防重复提交留言/点赞
     */
    public Boolean setIfAbsent(String key, Object value, long timeout, TimeUnit unit) {
        return redisTemplate.opsForValue().setIfAbsent(key, value, timeout, unit);
    }

    /**
     * 读取普通缓存
     */
    @SuppressWarnings("unchecked")
    public <T> T get(String key) {
        return (T) redisTemplate.opsForValue().get(key);
    }

    /**
     * 🎯 原子自增（用于高频统计文章阅读量、PV 计数）
     */
    public Long incr(String key, long delta) {
        return redisTemplate.opsForValue().increment(key, delta);
    }

    /**
     * 原子自减
     */
    public Long decr(String key, long delta) {
        return redisTemplate.opsForValue().decrement(key, delta);
    }


    // ================== 🔒 3. Set (无序集合) 点赞去重/收藏中枢 ==================

    /**
     * 🎯 向集合中添加元素（支持多元素加入）
     * 业务：用户 [userId] 对文章 [articleId] 点赞，sAdd("blog:like:" + articleId, userId)
     */
    public Long sAdd(String key, Object... values) {
        return redisTemplate.opsForSet().add(key, values);
    }

    /**
     * 🎯 移除集合中的指定元素（取消点赞/取消收藏）
     */
    public Long sRemove(String key, Object... values) {
        return redisTemplate.opsForSet().remove(key, values);
    }

    /**
     * 🎯 核心点名方法：检查集合中是否包含该元素（反显高亮状态）
     * 业务：判断当前登录用户是否点赞过该文章，极快，时间复杂度 O(1)
     */
    public Boolean sIsMember(String key, Object value) {
        return redisTemplate.opsForSet().isMember(key, value);
    }

    /**
     * 获取集合的整体物理尺寸（统计总点赞量/总收藏量）
     */
    public Long sSize(String key) {
        return redisTemplate.opsForSet().size(key);
    }

    /**
     * 获取集合中的所有成员（不建议大数据量使用）
     */
    public Set<Object> sMembers(String key) {
        return redisTemplate.opsForSet().members(key);
    }
    /**
     * 从 Set 集合中原子随机弹出一个元素（消费后即移除）
     * 适用于“脏集合”消费场景：先弹出再落库，避免落库期间新写入的脏数据被误删。
     */
    public Object sPop(String key) {
        return redisTemplate.opsForSet().pop(key);
    }

    /**
     * 🎯 非阻塞游标扫描匹配特定前缀的 Key（使用 SCAN 替代生产禁用的 KEYS *）
     * 说明：KEYS * 会 O(N) 阻塞 Redis 单线程事件循环；SCAN 分批迭代，对线上服务无阻塞风险。
     */
    public Set<String> keys(String pattern) {
        Set<String> matchedKeys = new HashSet<>();
        ScanOptions options = ScanOptions.scanOptions()
                .match(pattern)
                .count(200)
                .build();
        stringRedisTemplate.execute((RedisCallback<Void>) connection -> {
            try (Cursor<byte[]> cursor = connection.keyCommands().scan(options)) {
                while (cursor.hasNext()) {
                    matchedKeys.add(new String(cursor.next(), StandardCharsets.UTF_8));
                }
            }
            return null;
        });
        return matchedKeys;
    }

    // ================== ⚡ 6. Lua 原子脚本与轻量级分布式锁 ==================

    /**
     * 执行返回 Long 类型的 Lua 原子脚本（基于 StringRedisTemplate，确保 ARGV 为纯字符串）
     */
    public Long executeLua(DefaultRedisScript<Long> script, List<String> keys, String... args) {
        return stringRedisTemplate.execute(script, keys, (Object[]) args);
    }

    /**
     * 尝试获取轻量级 Redis 分布式锁（原子 SET key token NX EX ttlSeconds）
     *
     * @param lockKey    锁的 Redis Key
     * @param token      持有者唯一标识（建议使用 UUID，用于解锁时校验归属）
     * @param ttlSeconds 锁自动过期时间（秒），防止持有者宕机引发死锁
     * @return true 表示加锁成功，false 表示锁已被其他节点占用
     */
    public boolean tryLock(String lockKey, String token, long ttlSeconds) {
        Boolean acquired = stringRedisTemplate.opsForValue()
                .setIfAbsent(lockKey, token, ttlSeconds, TimeUnit.SECONDS);
        return Boolean.TRUE.equals(acquired);
    }

    /**
     * 原子释放分布式锁（仅当锁的值与当前 token 一致时才删除，防误删其他节点的锁）
     *
     * @param lockKey 锁的 Redis Key
     * @param token   加锁时生成的唯一标识
     * @return true 表示成功释放锁，false 表示锁已过期或已归属其他节点
     */
    public boolean unlock(String lockKey, String token) {
        Long result = executeLua(UNLOCK_SCRIPT, Collections.singletonList(lockKey), token);
        return result != null && result == 1L;
    }

    // ================== 🗄️ 4. Hash (哈希表) 复杂结构/用户缓存块 ==================

    /**
     * 存放 Hash 单元
     */
    public void hSet(String key, String hashKey, Object value) {
        redisTemplate.opsForHash().put(key, hashKey, value);
    }

    /**
     * 批量存放 Hash 单元
     */
    public void hSetAll(String key, Map<String, Object> map) {
        redisTemplate.opsForHash().putAll(key, map);
    }

    /**
     * 获取 Hash 单元中的指定属性值
     */
    @SuppressWarnings("unchecked")
    public <T> T hGet(String key, String hashKey) {
        return (T) redisTemplate.opsForHash().get(key, hashKey);
    }

    /**
     * 获取指定 Key 下完整的哈希映射
     */
    public Map<Object, Object> hGetAll(String key) {
        return redisTemplate.opsForHash().entries(key);
    }

    /**
     * 删除 Hash 中的某些属性字段
     */
    public Long hDelete(String key, Object... hashKeys) {
        return redisTemplate.opsForHash().delete(key, hashKeys);
    }


    // ================== 📊 5. ZSet (有序集合) 热门博文/排行榜实时解算 ==================

    /**
     * 向有序集合压入元素并附带权重分值 (Score)
     * 业务：根据 (浏览量*1 + 点赞*5) 计算文章热度排行榜
     */
    public Boolean zAdd(String key, Object value, double score) {
        return redisTemplate.opsForZSet().add(key, value, score);
    }

    /**
     * 递增有序集合中某个成员的权重分值
     */
    public Double zIncrementScore(String key, Object value, double delta) {
        return redisTemplate.opsForZSet().incrementScore(key, value, delta);
    }

    /**
     * 获取从大到小（热度降序）排名前 N 的极客内容队列
     */
    public Set<Object> zReverseRange(String key, long start, long end) {
        return redisTemplate.opsForZSet().reverseRange(key, start, end);
    }
    /**
     * 降序获取 ZSet 的成员与分数 (完整版)
     * @param key 缓存Key
     * @param start 起始位置 (0)
     * @param end 结束位置 (-1 代表全部)
     */
    public Set<ZSetOperations.TypedTuple<Object>> zReverseRangeWithScores(String key, long start, long end) {
        return redisTemplate.opsForZSet().reverseRangeWithScores(key, start, end);
    }
}