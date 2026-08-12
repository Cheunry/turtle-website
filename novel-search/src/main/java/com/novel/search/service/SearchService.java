package com.novel.search.service;

import com.novel.search.dto.req.BookSearchReqDto;
import com.novel.search.dto.resp.SearchBookRespDto;
import com.novel.common.resp.PageRespDto;
import com.novel.common.resp.RestResp;

public interface SearchService {

    RestResp<PageRespDto<SearchBookRespDto>> searchBooks(BookSearchReqDto bookSearchReqDto);

}
