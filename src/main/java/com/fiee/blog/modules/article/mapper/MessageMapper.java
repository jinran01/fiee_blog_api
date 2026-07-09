package com.fiee.blog.modules.article.mapper;

import com.fiee.blog.modules.article.entity.Message;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
* @author FIEE
* @description 针对表【tb_message(全息留声留言板数据表)】的数据库操作Mapper
* @createDate 2026-06-20 10:49:00
* @Entity com.fiee.blog.modules.article.entity.Message
*/
@Mapper
public interface MessageMapper extends BaseMapper<Message> {

}




