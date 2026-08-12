package com.novel.search.dto.resp;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SearchBookDocument {
    private Long id;
    private Integer workDirection;
    private Long categoryId;
    private String categoryName;
    private String picUrl;
    private String bookName;
    private Long authorId;
    private String authorName;
    private String bookDesc;
    private Integer score;
    private Integer bookStatus;
    private Long visitCount;
    private Integer wordCount;
    private Integer commentCount;
    private String lastChapterName;
    private Long lastChapterUpdateTime;
    private Integer isVip;
    private List<Float> embedding;
    private Long version;
}
