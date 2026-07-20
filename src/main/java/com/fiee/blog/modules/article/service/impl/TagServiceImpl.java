package com.fiee.blog.modules.article.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.fiee.blog.exception.BusinessException;
import com.fiee.blog.modules.article.entity.ArticleTag;
import com.fiee.blog.modules.article.entity.Tag;
import com.fiee.blog.modules.article.model.vo.PortalTagVO;
import com.fiee.blog.modules.article.param.TagQueryParam;
import com.fiee.blog.modules.article.service.ArticleTagService;
import com.fiee.blog.modules.article.service.TagService;
import com.fiee.blog.modules.article.mapper.TagMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

/**
* @author FIEE
* @description 针对表【tb_tag(文章标签表)】的数据库操作Service实现
* @createDate 2026-06-13 18:18:38
*/
@Service
public class TagServiceImpl extends ServiceImpl<TagMapper, Tag>
    implements TagService{
    @Autowired
    private ArticleTagService articleTagService;

    @Override
    public List<String> getAllTagNames() {
        // 查询所有标签实体并提取其 tagName 属性，保证传输载荷极度轻量化
        List<Tag> list = this.list(new LambdaQueryWrapper<Tag>().orderByDesc(Tag::getCreateTime));
        return list.stream()
                .map(Tag::getTagName)
                .collect(Collectors.toList());
    }

    @Override
    public List<PortalTagVO> getPortalTagList() {
        return baseMapper.selectPortalTagList();
    }

    /**
     * 条件检索与分页拼接
     * 🎯 已重构：使用统一的 BasePageParam 构建核心分页，保持和用户分页业务高度一致
     */
    @Override
    public IPage<Tag> getTagPage(TagQueryParam queryParam) {
        // 1. 利用基类 BasePageParam 提供的 buildPage() 方法快速生成 MyBatis-Plus 分页拦截对象
        Page<Tag> page = queryParam.buildPage();

        // 2. 构建条件查询器
        LambdaQueryWrapper<Tag> wrapper = new LambdaQueryWrapper<>();
        if (queryParam.getTagName() != null && !queryParam.getTagName().trim().isEmpty()) {
            wrapper.like(Tag::getTagName, queryParam.getTagName().trim());
        }
        wrapper.orderByDesc(Tag::getCreateTime);

        // 3. 执行 MyBatis-Plus 物理分页查询并直接返回
        return this.page(page, wrapper);
    }


    /**
     * 多场景融合落库 (含重名校验)
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void saveOrUpdateTag(Tag tag) {
        if (tag.getTagName() == null || tag.getTagName().trim().isEmpty()) {
            throw new BusinessException("操作受阻：标签名称不能为空");
        }

        String trimmedName = tag.getTagName().trim();
        tag.setTagName(trimmedName);

        LambdaQueryWrapper<Tag> wrapper = new LambdaQueryWrapper<Tag>()
                .eq(Tag::getTagName, trimmedName);
        if (tag.getId() != null) {
            wrapper.ne(Tag::getId, tag.getId());
        }
        if (this.count(wrapper) > 0) {
            throw new BusinessException("该标签名称 \"" + trimmedName + "\" 已经存在，请勿重复登记");
        }

        if (tag.getId() == null) {
            tag.setCreateTime(LocalDateTime.now());
        }

        this.saveOrUpdate(tag);
    }

    /**
     * 级联事务物理清理
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteTag(Long id) {
        Tag tag = this.getById(id);
        if (tag == null) {
            throw new BusinessException("删除失败：目标标签已被删除或不存在");
        }
        articleTagService.remove(
                new LambdaQueryWrapper<ArticleTag>().eq(ArticleTag::getTagId, id)
        );

        this.removeById(id);
    }
}




