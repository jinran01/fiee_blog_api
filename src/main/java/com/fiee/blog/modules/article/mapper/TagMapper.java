package com.fiee.blog.modules.article.mapper;

import com.fiee.blog.modules.article.entity.Tag;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.fiee.blog.modules.article.model.vo.PortalTagVO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
* @author FIEE
* @description 针对表【tb_tag(文章标签表)】的数据库操作Mapper
* @createDate 2026-06-13 18:18:38
* @Entity com.fiee.blog.modules.article.entity.Tag
*/
@Mapper
public interface TagMapper extends BaseMapper<Tag> {

    List<PortalTagVO> selectPortalTagList();
}




