package com.novel.search.dto.resp;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SearchBookRespDto {
    private Long id;
    private String bookName;
    private String categoryName;
    private String authorName;
    private Integer wordCount;
    private String lastChapterName;
    private Integer bookStatus;
    private String picUrl;
}
