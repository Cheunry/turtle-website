package com.novel.book.controller.inner;

import com.novel.book.dto.resp.BookEsRespDto;
import com.novel.book.dto.resp.BookInfoRespDto;
import com.novel.book.service.BookSearchService;
import com.novel.common.constant.ApiRouterConsts;
import com.novel.common.constant.ErrorCodeEnum;
import com.novel.common.resp.RestResp;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "InnerBookController", description = "仅供投影修复和重建使用的窄查询")
@RestController
@RequestMapping(ApiRouterConsts.API_INNER_BOOK_URL_PREFIX)
@RequiredArgsConstructor
public class InnerBookController {

    private final BookSearchService bookSearchService;

    @Operation(summary = "批量取得书架摘要，仅用于投影修复")
    @PostMapping("/summaries:batchGet")
    public RestResp<List<BookInfoRespDto>> batchGetSummaries(@RequestBody List<Long> bookIds) {
        if (bookIds == null || bookIds.isEmpty() || bookIds.size() > 200) {
            return RestResp.fail(ErrorCodeEnum.USER_REQUEST_PARAM_ERROR, "bookIds 数量必须为 1..200");
        }
        return bookSearchService.listBookInfoByIdsForBookshelf(bookIds);
    }

    @Operation(summary = "分页取得搜索索引快照，仅用于重建或修复")
    @GetMapping("/index-snapshots")
    public RestResp<List<BookEsRespDto>> indexSnapshots(
            @RequestParam(defaultValue = "0") Long afterId,
            @RequestParam(defaultValue = "500") Integer limit) {
        if (afterId == null || afterId < 0 || limit == null || limit < 1 || limit > 500) {
            return RestResp.fail(ErrorCodeEnum.USER_REQUEST_PARAM_ERROR, "limit 必须为 1..500");
        }
        RestResp<List<BookEsRespDto>> response = bookSearchService.listNextEsBooks(afterId);
        if (!response.isOk() || response.getData() == null || response.getData().size() <= limit) {
            return response;
        }
        return RestResp.ok(response.getData().subList(0, limit));
    }
}
