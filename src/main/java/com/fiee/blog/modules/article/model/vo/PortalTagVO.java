package com.fiee.blog.modules.article.model.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "Portal tag and published article count")
public class PortalTagVO {

    @Schema(description = "Tag id")
    private Long id;

    @Schema(description = "Tag name")
    private String tagName;

    @Schema(description = "Alias for frontend components")
    private String name;

    @Schema(description = "Published article count")
    private Long count;

    public void setTagName(String tagName) {
        this.tagName = tagName;
        this.name = tagName;
    }
}
