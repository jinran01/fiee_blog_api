package com.fiee.blog.modules.article.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.fiee.blog.modules.article.entity.ArticleTag;
import com.fiee.blog.modules.article.service.ArticleTagService;
import com.fiee.blog.modules.article.mapper.ArticleTagMapper;
import org.springframework.stereotype.Service;

/**
* @author FIEE
* @description 针对表【tb_article_tag(文章-标签关联表)】的数据库操作Service实现
* @createDate 2026-06-17 23:07:20
*/
@Service
public class ArticleTagServiceImpl extends ServiceImpl<ArticleTagMapper, ArticleTag>
    implements ArticleTagService{

}




