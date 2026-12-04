package com.fiee.blog.modules.system.service.impl;

import cn.dev33.satoken.stp.StpUtil;
import com.aliyun.oss.OSS;
import com.aliyun.oss.OSSClientBuilder;
import com.aliyun.oss.model.DeleteObjectsRequest;
import com.aliyun.oss.model.ListObjectsV2Request;
import com.aliyun.oss.model.ListObjectsV2Result;
import com.aliyun.oss.model.OSSObjectSummary;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.fiee.blog.common.storage.StorageProperties;
import com.fiee.blog.exception.BusinessException;
import com.fiee.blog.modules.article.entity.Article;
import com.fiee.blog.modules.article.entity.Comment;
import com.fiee.blog.modules.article.entity.Message;
import com.fiee.blog.modules.article.mapper.ArticleMapper;
import com.fiee.blog.modules.article.mapper.CommentMapper;
import com.fiee.blog.modules.article.mapper.MessageMapper;
import com.fiee.blog.modules.system.entity.FriendLink;
import com.fiee.blog.modules.system.entity.OssFile;
import com.fiee.blog.modules.system.entity.SysConfig;
import com.fiee.blog.modules.system.entity.User;
import com.fiee.blog.modules.system.mapper.FriendLinkMapper;
import com.fiee.blog.modules.system.mapper.OssFileMapper;
import com.fiee.blog.modules.system.mapper.SysConfigMapper;
import com.fiee.blog.modules.system.mapper.UserMapper;
import com.fiee.blog.modules.system.model.dto.OssFileRecordDTO;
import com.fiee.blog.modules.system.model.dto.OssSyncDTO;
import com.fiee.blog.modules.system.model.vo.OssFileCheckVO;
import com.fiee.blog.modules.system.model.vo.OssFileVO;
import com.fiee.blog.modules.system.model.vo.OssOrphanScanVO;
import com.fiee.blog.modules.system.model.vo.OssSyncVO;
import com.fiee.blog.modules.system.param.OssFileQueryParam;
import com.fiee.blog.modules.system.service.EsDownloadForOssService;
import com.fiee.blog.modules.system.service.OssFileService;
import com.fiee.blog.utils.TransactionAfterCommitUtils;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.DigestUtils;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * OSS 素材管理与 MD5 秒传服务实现
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OssFileServiceImpl extends ServiceImpl<OssFileMapper, OssFile> implements OssFileService {

    private static final Pattern MD5_PATTERN = Pattern.compile("^[a-f0-9]{32}$");
    private static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final int OSS_DELETE_BATCH_SIZE = 1000;

    private final StorageProperties storageProperties;
    private final ArticleMapper articleMapper;
    private final UserMapper userMapper;
    private final SysConfigMapper sysConfigMapper;
    private final FriendLinkMapper friendLinkMapper;
    private final CommentMapper commentMapper;
    private final MessageMapper messageMapper;
    private final EsDownloadForOssService esDownloadForOssService;

    private OSS aliyunOssClient;

    @PostConstruct
    public void init() {
        if ("aliyun".equalsIgnoreCase(storageProperties.getType())) {
            StorageProperties.Aliyun aliyun = storageProperties.getAliyun();
            if (aliyun != null && StringUtils.isNoneBlank(aliyun.getEndpoint(), aliyun.getAccessKeyId(), aliyun.getAccessKeySecret())) {
                this.aliyunOssClient = new OSSClientBuilder().build(
                        aliyun.getEndpoint(),
                        aliyun.getAccessKeyId(),
                        aliyun.getAccessKeySecret()
                );
            }
        }
    }

    @PreDestroy
    public void destroy() {
        if (aliyunOssClient != null) {
            aliyunOssClient.shutdown();
            log.info("🔌 [素材管理] 阿里云 OSS 客户端已安全关闭");
        }
    }

    @Override
    public OssFileCheckVO checkByMd5(String md5, String bizType) {
        if (StringUtils.isBlank(md5)) {
            throw new BusinessException(400, "文件 MD5 不能为空");
        }
        String normalizedMd5 = md5.trim().toLowerCase(Locale.ROOT);
        if (!MD5_PATTERN.matcher(normalizedMd5).matches()) {
            throw new BusinessException(400, "文件 MD5 格式不正确，需为 32 位小写十六进制");
        }

        OssFile existing = this.getOne(new LambdaQueryWrapper<OssFile>()
                .eq(OssFile::getFileMd5, normalizedMd5)
                .last("LIMIT 1"));
        if (existing == null) {
            return new OssFileCheckVO(false, null);
        }
        return new OssFileCheckVO(true, convertToVO(existing));
    }

    @Override
    public OssFileVO recordUploadedFile(OssFileRecordDTO dto) {
        String normalizedMd5 = dto.getFileMd5().trim().toLowerCase(Locale.ROOT);
        if (!MD5_PATTERN.matcher(normalizedMd5).matches()) {
            throw new BusinessException(400, "文件 MD5 格式不正确，需为 32 位十六进制字符串");
        }

        String normalizedKey = normalizeAndValidateKey(dto.getFileKey());
        String bizType = "text".equalsIgnoreCase(dto.getBizType()) ? "text" : "image";
        String fileUrl = StringUtils.isNotBlank(dto.getFileUrl())
                ? dto.getFileUrl().trim()
                : buildPublicFileUrl(normalizedKey);
        String originalName = dto.getOriginalName().trim();
        if (originalName.length() > 255) {
            originalName = originalName.substring(0, 255);
        }

        OssFile entity = new OssFile();
        entity.setFileMd5(normalizedMd5);
        entity.setFileKey(normalizedKey);
        entity.setFileUrl(fileUrl);
        entity.setOriginalName(originalName);
        entity.setFileSize(dto.getFileSize() != null && dto.getFileSize() >= 0 ? dto.getFileSize() : 0L);
        entity.setContentType(StringUtils.isNotBlank(dto.getContentType())
                ? dto.getContentType().trim()
                : guessContentType(originalName));
        entity.setBizType(bizType);
        entity.setUploadUserId(StpUtil.isLogin() ? StpUtil.getLoginIdAsLong() : null);
        entity.setCreateTime(LocalDateTime.now());

        try {
            this.save(entity);
            return convertToVO(entity);
        } catch (DuplicateKeyException e) {
            // 并发上传同一文件触发唯一索引冲突：幂等回查并返回已有记录
            OssFile existing = this.getOne(new LambdaQueryWrapper<OssFile>()
                    .eq(OssFile::getFileMd5, normalizedMd5)
                    .or()
                    .eq(OssFile::getFileKey, normalizedKey)
                    .last("LIMIT 1"));
            if (existing != null) {
                return convertToVO(existing);
            }
            throw e;
        }
    }

    @Override
    public IPage<OssFileVO> getOssFilePage(OssFileQueryParam queryParam) {
        if (queryParam.getSize() == null || queryParam.getSize() < 1) {
            queryParam.setSize(24);
        }
        Page<OssFile> page = queryParam.buildPage();

        LambdaQueryWrapper<OssFile> wrapper = new LambdaQueryWrapper<>();
        if (StringUtils.isNotBlank(queryParam.getBizType())) {
            wrapper.eq(OssFile::getBizType, queryParam.getBizType().trim().toLowerCase(Locale.ROOT));
        }
        if (StringUtils.isNotBlank(queryParam.getKeyword())) {
            wrapper.like(OssFile::getOriginalName, queryParam.getKeyword().trim());
        }
        wrapper.orderByDesc(OssFile::getCreateTime).orderByDesc(OssFile::getId);

        IPage<OssFile> entityPage = this.page(page, wrapper);
        Page<OssFileVO> resultPage = new Page<>(entityPage.getCurrent(), entityPage.getSize(), entityPage.getTotal());
        List<OssFileVO> voList = entityPage.getRecords().stream()
                .map(this::convertToVO)
                .collect(Collectors.toList());
        resultPage.setRecords(voList);
        return resultPage;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int deleteOssFiles(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            throw new BusinessException(400, "请选择要删除的素材");
        }
        List<Long> distinctIds = ids.stream()
                .filter(Objects::nonNull)
                .distinct()
                .collect(Collectors.toList());
        if (distinctIds.isEmpty()) {
            throw new BusinessException(400, "请选择要删除的素材");
        }

        List<OssFile> files = this.listByIds(distinctIds);
        if (files == null || files.isEmpty()) {
            return 0;
        }

        // 1. 路径白名单校验，防止越权删除桶内非业务目录对象
        List<String> keysToDelete = new ArrayList<>(files.size());
        for (OssFile file : files) {
            keysToDelete.add(normalizeAndValidateKey(file.getFileKey()));
        }

        // 2. 防误删引用校验（文章封面/正文、用户头像）
        checkFileReferencesBeforeDelete(files);

        // 3. 删除数据库记录
        List<Long> existIds = files.stream().map(OssFile::getId).collect(Collectors.toList());
        this.removeByIds(existIds);

        // 4. 事务提交后再同步删除云端 OSS 文件，避免 DB 回滚但云端文件已删
        TransactionAfterCommitUtils.runAfterCommit(() -> deleteObjectsFromCloudSafely(keysToDelete));

        return existIds.size();
    }

    @Override
    public OssSyncVO syncHistoryFiles(OssSyncDTO syncDTO) {
        if (aliyunOssClient == null) {
            throw new BusinessException(500, "当前未启用阿里云 OSS 客户端，无法执行历史存量同步");
        }

        StorageProperties.Aliyun aliyun = storageProperties.getAliyun();
        String basePrefix = resolveAllowedPrefix();
        List<String> targetPrefixes;
        if (syncDTO != null && syncDTO.getPrefixes() != null && !syncDTO.getPrefixes().isEmpty()) {
            targetPrefixes = new ArrayList<>();
            for (String p : syncDTO.getPrefixes()) {
                if (StringUtils.isNotBlank(p)) {
                    String clean = p.trim();
                    while (clean.startsWith("/")) {
                        clean = clean.substring(1);
                    }
                    if (clean.contains("..") || !clean.startsWith(basePrefix)) {
                        throw new BusinessException(400, "非法同步目录前缀：" + p);
                    }
                    targetPrefixes.add(clean);
                }
            }
            if (targetPrefixes.isEmpty()) {
                targetPrefixes = Arrays.asList(basePrefix + "images/", basePrefix + "texts/");
            }
        } else {
            targetPrefixes = Arrays.asList(basePrefix + "images/", basePrefix + "texts/");
        }

        // 预先加载库中已有的 file_key 和 file_md5 用于去重
        List<OssFile> existingFiles = this.list(new LambdaQueryWrapper<OssFile>()
                .select(OssFile::getFileKey, OssFile::getFileMd5));
        Set<String> existingKeys = existingFiles.stream()
                .map(OssFile::getFileKey)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Set<String> existingMd5s = existingFiles.stream()
                .map(OssFile::getFileMd5)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());

        Long operatorId = StpUtil.isLogin() ? StpUtil.getLoginIdAsLong() : null;
        int syncedCount = 0;
        int skippedCount = 0;

        for (String prefix : targetPrefixes) {
            String continuationToken = null;
            do {
                ListObjectsV2Request request = new ListObjectsV2Request(aliyun.getBucketName())
                        .withPrefix(prefix)
                        .withMaxKeys(500);
                if (continuationToken != null) {
                    request.setContinuationToken(continuationToken);
                }

                ListObjectsV2Result result = aliyunOssClient.listObjectsV2(request);
                List<OSSObjectSummary> summaries = result.getObjectSummaries();
                if (summaries != null) {
                    for (OSSObjectSummary summary : summaries) {
                        String key = summary.getKey();
                        // 过滤空目录占位对象
                        if (StringUtils.isBlank(key) || key.endsWith("/")) {
                            continue;
                        }
                        if (existingKeys.contains(key)) {
                            skippedCount++;
                            continue;
                        }

                        String md5 = extractMd5FromEtagOrKey(summary.getETag(), key);
                        if (existingMd5s.contains(md5)) {
                            skippedCount++;
                            continue;
                        }

                        String originalName = extractFileName(key);
                        String bizType = inferBizType(key, originalName);

                        OssFile entity = new OssFile();
                        entity.setFileMd5(md5);
                        entity.setFileKey(key);
                        entity.setFileUrl(buildPublicFileUrl(key));
                        entity.setOriginalName(originalName);
                        entity.setFileSize(summary.getSize());
                        entity.setContentType(guessContentType(originalName));
                        entity.setBizType(bizType);
                        entity.setUploadUserId(operatorId);
                        entity.setCreateTime(summary.getLastModified() != null
                                ? LocalDateTime.ofInstant(summary.getLastModified().toInstant(), ZoneId.systemDefault())
                                : LocalDateTime.now());

                        try {
                            this.save(entity);
                            existingKeys.add(key);
                            existingMd5s.add(md5);
                            syncedCount++;
                        } catch (DuplicateKeyException dup) {
                            skippedCount++;
                        }
                    }
                }
                continuationToken = result.isTruncated() ? result.getNextContinuationToken() : null;
            } while (continuationToken != null);
        }

        log.info("🔄 [OSS历史同步完成] 新增入库: {} 条，跳过已存在: {} 条", syncedCount, skippedCount);
        return new OssSyncVO(syncedCount, skippedCount);
    }

    @Override
    public OssOrphanScanVO scanOrphanFiles(String bizType) {
        LambdaQueryWrapper<OssFile> fileWrapper = new LambdaQueryWrapper<>();
        if (StringUtils.isNotBlank(bizType)) {
            fileWrapper.eq(OssFile::getBizType, bizType.trim().toLowerCase(Locale.ROOT));
        }
        fileWrapper.orderByDesc(OssFile::getCreateTime).orderByDesc(OssFile::getId);
        List<OssFile> allFiles = this.list(fileWrapper);
        if (allFiles == null || allFiles.isEmpty()) {
            return OssOrphanScanVO.builder()
                    .totalScanned(0)
                    .orphanCount(0)
                    .totalOrphanSize(0L)
                    .failedMarkdownCount(0)
                    .orphans(Collections.emptyList())
                    .build();
        }

        // 1. 收集数据库中所有表直接引用的路径/URL（精确集合 + 文本块包含匹配）
        Set<String> exactRefs = new HashSet<>();
        List<String> textBlobs = new ArrayList<>();
        Set<String> markdownPaths = new LinkedHashSet<>();

        List<Article> articles = articleMapper.selectList(new LambdaQueryWrapper<Article>()
                .select(Article::getCoverUrl, Article::getContent));
        if (articles != null) {
            for (Article a : articles) {
                addRefIfNotBlank(exactRefs, a.getCoverUrl());
                if (StringUtils.isNotBlank(a.getContent())) {
                    String contentPath = a.getContent().trim();
                    exactRefs.add(contentPath);
                    markdownPaths.add(contentPath);
                }
            }
        }

        List<User> users = userMapper.selectList(new LambdaQueryWrapper<User>().select(User::getAvatar));
        if (users != null) {
            users.forEach(u -> addRefIfNotBlank(exactRefs, u.getAvatar()));
        }

        List<FriendLink> links = friendLinkMapper.selectList(new LambdaQueryWrapper<FriendLink>().select(FriendLink::getLinkAvatar));
        if (links != null) {
            links.forEach(l -> addRefIfNotBlank(exactRefs, l.getLinkAvatar()));
        }

        List<Comment> comments = commentMapper.selectList(new LambdaQueryWrapper<Comment>().select(Comment::getAvatar));
        if (comments != null) {
            comments.forEach(c -> addRefIfNotBlank(exactRefs, c.getAvatar()));
        }

        List<Message> messages = messageMapper.selectList(new LambdaQueryWrapper<Message>().select(Message::getAvatar));
        if (messages != null) {
            messages.forEach(m -> addRefIfNotBlank(exactRefs, m.getAvatar()));
        }

        List<SysConfig> configs = sysConfigMapper.selectList(new LambdaQueryWrapper<SysConfig>().select(SysConfig::getConfigValue));
        if (configs != null) {
            for (SysConfig cfg : configs) {
                if (StringUtils.isNotBlank(cfg.getConfigValue())) {
                    textBlobs.add(cfg.getConfigValue());
                }
            }
        }

        // 2. 若本次扫描包含图片，则拉取所有文章对应的 .md 正文内容，避免误删正文内嵌插图
        boolean needScanMarkdownImages = allFiles.stream().anyMatch(f -> !"text".equalsIgnoreCase(f.getBizType()));
        int failedMarkdownCount = 0;
        if (needScanMarkdownImages && !markdownPaths.isEmpty()) {
            for (String mdPath : markdownPaths) {
                try {
                    byte[] bytes = esDownloadForOssService.downloadTextFile(mdPath);
                    if (bytes != null && bytes.length > 0) {
                        textBlobs.add(new String(bytes, StandardCharsets.UTF_8));
                    }
                } catch (Exception e) {
                    failedMarkdownCount++;
                    log.warn("⚠️ [孤儿素材扫描] 拉取文章正文失败，path={}", mdPath, e);
                }
            }
        }

        // 3. 过滤出真正零引用的孤儿素材
        List<OssFileVO> orphanVOs = new ArrayList<>();
        long totalOrphanSize = 0L;
        for (OssFile file : allFiles) {
            if (isReferenced(file, exactRefs, textBlobs)) {
                continue;
            }
            orphanVOs.add(convertToVO(file));
            if (file.getFileSize() != null && file.getFileSize() > 0) {
                totalOrphanSize += file.getFileSize();
            }
        }

        String warning = failedMarkdownCount > 0
                ? "有 " + failedMarkdownCount + " 篇文章的 Markdown 正文拉取失败，删除图片前请人工核对，避免误删正文插图"
                : null;

        log.info("🔍 [孤儿素材扫描完成] 总扫描: {}，孤儿数: {}，可释放字节: {}，MD拉取失败: {}",
                allFiles.size(), orphanVOs.size(), totalOrphanSize, failedMarkdownCount);

        return OssOrphanScanVO.builder()
                .totalScanned(allFiles.size())
                .orphanCount(orphanVOs.size())
                .totalOrphanSize(totalOrphanSize)
                .failedMarkdownCount(failedMarkdownCount)
                .warning(warning)
                .orphans(orphanVOs)
                .build();
    }

    private void addRefIfNotBlank(Set<String> exactRefs, String val) {
        if (StringUtils.isNotBlank(val)) {
            String trimmed = val.trim();
            exactRefs.add(trimmed);
            if (trimmed.startsWith("/")) {
                exactRefs.add(trimmed.substring(1));
            }
        }
    }

    private boolean isReferenced(OssFile file, Set<String> exactRefs, List<String> textBlobs) {
        String key = file.getFileKey();
        String url = file.getFileUrl();
        if (StringUtils.isNotBlank(key) && exactRefs.contains(key)) {
            return true;
        }
        if (StringUtils.isNotBlank(url) && exactRefs.contains(url)) {
            return true;
        }
        if (StringUtils.isNotBlank(key)) {
            for (String blob : textBlobs) {
                if (blob.contains(key)) {
                    return true;
                }
            }
        }
        return false;
    }

    // ==================== 内部辅助方法 ====================

    private void checkFileReferencesBeforeDelete(List<OssFile> files) {
        Set<String> refCandidates = new HashSet<>();
        for (OssFile file : files) {
            if (StringUtils.isNotBlank(file.getFileKey())) {
                refCandidates.add(file.getFileKey());
            }
            if (StringUtils.isNotBlank(file.getFileUrl())) {
                refCandidates.add(file.getFileUrl());
            }
        }
        if (refCandidates.isEmpty()) {
            return;
        }

        // 1. 校验是否被文章封面或正文引用
        List<Article> refArticles = articleMapper.selectList(new LambdaQueryWrapper<Article>()
                .select(Article::getId, Article::getCoverUrl, Article::getContent)
                .in(Article::getCoverUrl, refCandidates)
                .or()
                .in(Article::getContent, refCandidates));
        if (refArticles != null && !refArticles.isEmpty()) {
            Set<String> usedValues = new HashSet<>();
            for (Article a : refArticles) {
                if (StringUtils.isNotBlank(a.getCoverUrl())) {
                    usedValues.add(a.getCoverUrl());
                }
                if (StringUtils.isNotBlank(a.getContent())) {
                    usedValues.add(a.getContent());
                }
            }
            for (OssFile f : files) {
                if (usedValues.contains(f.getFileKey()) || usedValues.contains(f.getFileUrl())) {
                    throw new BusinessException(400, "文件「" + f.getOriginalName() + "」正在被文章封面或正文引用，请先更换后再删除");
                }
            }
        }

        // 2. 校验是否被用户头像引用
        List<User> refUsers = userMapper.selectList(new LambdaQueryWrapper<User>()
                .select(User::getId, User::getAvatar)
                .in(User::getAvatar, refCandidates));
        if (refUsers != null && !refUsers.isEmpty()) {
            Set<String> usedAvatars = refUsers.stream()
                    .map(User::getAvatar)
                    .filter(StringUtils::isNotBlank)
                    .collect(Collectors.toSet());
            for (OssFile f : files) {
                if (usedAvatars.contains(f.getFileKey()) || usedAvatars.contains(f.getFileUrl())) {
                    throw new BusinessException(400, "文件「" + f.getOriginalName() + "」正在被用户头像引用，请先更换后再删除");
                }
            }
        }

        // 3. 校验是否被站点配置引用（默认头像、Logo、背景图等）
        List<SysConfig> configs = sysConfigMapper.selectList(new LambdaQueryWrapper<SysConfig>()
                .select(SysConfig::getConfigKey, SysConfig::getConfigValue));
        if (configs != null && !configs.isEmpty()) {
            for (OssFile f : files) {
                if (StringUtils.isBlank(f.getFileKey())) {
                    continue;
                }
                for (SysConfig cfg : configs) {
                    if (StringUtils.isNotBlank(cfg.getConfigValue()) && cfg.getConfigValue().contains(f.getFileKey())) {
                        throw new BusinessException(400, "文件「" + f.getOriginalName() + "」正在被站点配置引用，请先更换后再删除");
                    }
                }
            }
        }
    }

    private void deleteObjectsFromCloudSafely(List<String> keys) {
        if (keys == null || keys.isEmpty()) {
            return;
        }
        if (aliyunOssClient == null) {
            log.warn("⚠️ [素材删除] 未初始化阿里云 OSS 客户端，已跳过云端删除，keysCount={}", keys.size());
            return;
        }
        String bucketName = storageProperties.getAliyun().getBucketName();
        for (int i = 0; i < keys.size(); i += OSS_DELETE_BATCH_SIZE) {
            List<String> batch = keys.subList(i, Math.min(i + OSS_DELETE_BATCH_SIZE, keys.size()));
            try {
                DeleteObjectsRequest deleteRequest = new DeleteObjectsRequest(bucketName)
                        .withKeys(batch)
                        .withQuiet(true);
                aliyunOssClient.deleteObjects(deleteRequest);
            } catch (Exception e) {
                log.error("❌ [素材删除] 批量删除阿里云 OSS 文件异常，keys={}", batch, e);
            }
        }
    }

    private String resolveAllowedPrefix() {
        String prefix = null;
        if ("aliyun".equalsIgnoreCase(storageProperties.getType()) && storageProperties.getAliyun() != null) {
            prefix = storageProperties.getAliyun().getDirPrefix();
        } else if (storageProperties.getQiniu() != null) {
            prefix = storageProperties.getQiniu().getDirPrefix();
        }
        if (StringUtils.isBlank(prefix)) {
            return "blog/";
        }
        String clean = prefix.trim();
        while (clean.startsWith("/")) {
            clean = clean.substring(1);
        }
        return clean.endsWith("/") ? clean : clean + "/";
    }

    private String normalizeAndValidateKey(String rawKey) {
        if (StringUtils.isBlank(rawKey)) {
            throw new BusinessException(400, "OSS 文件路径(fileKey)不能为空");
        }
        String clean = rawKey.trim();
        while (clean.startsWith("/")) {
            clean = clean.substring(1);
        }
        String allowedPrefix = resolveAllowedPrefix();
        if (clean.contains("..") || !clean.startsWith(allowedPrefix)) {
            throw new BusinessException(403, "非法文件路径：仅允许操作 " + allowedPrefix + " 目录下的资源");
        }
        return clean;
    }

    private String buildPublicFileUrl(String fileKey) {
        if ("aliyun".equalsIgnoreCase(storageProperties.getType()) && storageProperties.getAliyun() != null) {
            StorageProperties.Aliyun aliyun = storageProperties.getAliyun();
            return "https://" + aliyun.getBucketName() + "." + aliyun.getEndpoint() + "/" + fileKey;
        }
        if (storageProperties.getQiniu() != null && StringUtils.isNotBlank(storageProperties.getQiniu().getDomain())) {
            String domain = storageProperties.getQiniu().getDomain().trim();
            return (domain.endsWith("/") ? domain : domain + "/") + fileKey;
        }
        return fileKey;
    }

    private String extractMd5FromEtagOrKey(String etag, String key) {
        if (StringUtils.isNotBlank(etag)) {
            String cleaned = etag.replace("\"", "").trim().toLowerCase(Locale.ROOT);
            if (MD5_PATTERN.matcher(cleaned).matches()) {
                return cleaned;
            }
        }
        return DigestUtils.md5DigestAsHex(key.getBytes(StandardCharsets.UTF_8));
    }

    private String extractFileName(String key) {
        int lastSlash = key.lastIndexOf('/');
        String name = (lastSlash >= 0 && lastSlash < key.length() - 1) ? key.substring(lastSlash + 1) : key;
        return name.length() > 255 ? name.substring(0, 255) : name;
    }

    private String inferBizType(String key, String fileName) {
        String lowerKey = key.toLowerCase(Locale.ROOT);
        String lowerName = fileName.toLowerCase(Locale.ROOT);
        if (lowerKey.contains("/texts/") || lowerName.endsWith(".md") || lowerName.endsWith(".txt")) {
            return "text";
        }
        return "image";
    }

    private String guessContentType(String fileName) {
        String lower = fileName != null ? fileName.toLowerCase(Locale.ROOT) : "";
        if (lower.endsWith(".png")) return "image/png";
        if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) return "image/jpeg";
        if (lower.endsWith(".gif")) return "image/gif";
        if (lower.endsWith(".webp")) return "image/webp";
        if (lower.endsWith(".svg")) return "image/svg+xml";
        if (lower.endsWith(".avif")) return "image/avif";
        if (lower.endsWith(".ico")) return "image/x-icon";
        if (lower.endsWith(".md")) return "text/markdown";
        if (lower.endsWith(".txt")) return "text/plain";
        if (lower.endsWith(".mp3")) return "audio/mpeg";
        return "application/octet-stream";
    }

    private OssFileVO convertToVO(OssFile entity) {
        return OssFileVO.builder()
                .id(entity.getId())
                .fileMd5(entity.getFileMd5())
                .fileKey(entity.getFileKey())
                .fileUrl(entity.getFileUrl())
                .originalName(entity.getOriginalName())
                .fileSize(entity.getFileSize())
                .contentType(entity.getContentType())
                .bizType(entity.getBizType())
                .uploadUserId(entity.getUploadUserId())
                .createTime(entity.getCreateTime() != null ? entity.getCreateTime().format(TIME_FORMATTER) : null)
                .build();
    }
}
