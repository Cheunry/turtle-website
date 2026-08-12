package com.novel.book.controller.front;

import com.novel.book.dto.req.*;
import com.novel.book.dto.resp.BookChapterRespDto;
import com.novel.book.dto.resp.BookInfoRespDto;
import com.novel.book.service.BookAuthorService;
import com.novel.common.auth.UserHolder;
import com.novel.common.constant.ErrorCodeEnum;
import com.novel.common.req.PageReqDto;
import com.novel.common.resp.PageRespDto;
import com.novel.common.resp.RestResp;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.web.bind.annotation.*;

/**
 * Author-facing book boundary. Identity fields are always derived from the authenticated token.
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/author/books")
public class AuthorBookController {

    private final BookAuthorService bookAuthorService;

    @PostMapping
    public RestResp<Void> createBook(@Valid @RequestBody BookAddReqDto dto) {
        if (!requireAuthor()) return RestResp.fail(ErrorCodeEnum.USER_UN_AUTH);
        dto.setAuthorId(UserHolder.getAuthorId());
        dto.setPenName(UserHolder.getAuthorPenName());
        return bookAuthorService.saveBook(dto);
    }

    @GetMapping
    public RestResp<PageRespDto<BookInfoRespDto>> listBooks(@ParameterObject BookPageReqDto dto) {
        if (!requireAuthor()) return RestResp.fail(ErrorCodeEnum.USER_UN_AUTH);
        dto.setAuthorId(UserHolder.getAuthorId());
        return bookAuthorService.listAuthorBooks(dto);
    }

    @GetMapping("/{bookId}")
    public RestResp<BookInfoRespDto> getBook(@PathVariable Long bookId) {
        if (!requireAuthor()) return RestResp.fail(ErrorCodeEnum.USER_UN_AUTH);
        return bookAuthorService.getBookByIdForAuthor(bookId, UserHolder.getAuthorId());
    }

    @PutMapping("/{bookId}")
    public RestResp<Void> updateBook(@PathVariable Long bookId, @Valid @RequestBody BookUptReqDto dto) {
        if (!requireAuthor()) return RestResp.fail(ErrorCodeEnum.USER_UN_AUTH);
        dto.setBookId(bookId);
        dto.setAuthorId(UserHolder.getAuthorId());
        return bookAuthorService.updateBook(dto);
    }

    @DeleteMapping("/{bookId}")
    public RestResp<Void> deleteBook(@PathVariable Long bookId) {
        if (!requireAuthor()) return RestResp.fail(ErrorCodeEnum.USER_UN_AUTH);
        BookDelReqDto dto = new BookDelReqDto();
        dto.setBookId(bookId);
        dto.setAuthorId(UserHolder.getAuthorId());
        return bookAuthorService.deleteBook(dto);
    }

    @PostMapping("/{bookId}/chapters")
    public RestResp<Void> createChapter(@PathVariable Long bookId, @Valid @RequestBody ChapterAddReqDto dto) {
        if (!requireAuthor()) return RestResp.fail(ErrorCodeEnum.USER_UN_AUTH);
        dto.setBookId(bookId);
        dto.setAuthorId(UserHolder.getAuthorId());
        return bookAuthorService.saveBookChapter(dto);
    }

    @GetMapping("/{bookId}/chapters")
    public RestResp<PageRespDto<BookChapterRespDto>> listChapters(
            @PathVariable Long bookId, @ParameterObject PageReqDto page) {
        if (!requireAuthor()) return RestResp.fail(ErrorCodeEnum.USER_UN_AUTH);
        ChapterPageReqDto dto = new ChapterPageReqDto();
        dto.setBookId(bookId);
        dto.setAuthorId(UserHolder.getAuthorId());
        dto.setPageNum(page.getPageNum());
        dto.setPageSize(page.getPageSize());
        return bookAuthorService.listBookChapters(dto);
    }

    @GetMapping("/{bookId}/chapters/{chapterNum}")
    public RestResp<BookChapterRespDto> getChapter(@PathVariable Long bookId, @PathVariable Integer chapterNum) {
        if (!requireAuthor()) return RestResp.fail(ErrorCodeEnum.USER_UN_AUTH);
        RestResp<BookInfoRespDto> ownership = bookAuthorService.getBookByIdForAuthor(bookId, UserHolder.getAuthorId());
        if (!ownership.isOk()) return RestResp.fail(ErrorCodeEnum.USER_UN_AUTH);
        return bookAuthorService.getBookChapter(bookId, chapterNum);
    }

    @PutMapping("/{bookId}/chapters/{chapterNum}")
    public RestResp<Void> updateChapter(@PathVariable Long bookId, @PathVariable Integer chapterNum,
                                        @Valid @RequestBody ChapterUptReqDto dto) {
        if (!requireAuthor()) return RestResp.fail(ErrorCodeEnum.USER_UN_AUTH);
        dto.setBookId(bookId);
        dto.setOldChapterNum(chapterNum);
        dto.setAuthorId(UserHolder.getAuthorId());
        return bookAuthorService.updateBookChapter(dto);
    }

    @DeleteMapping("/{bookId}/chapters/{chapterNum}")
    public RestResp<Void> deleteChapter(@PathVariable Long bookId, @PathVariable Integer chapterNum) {
        if (!requireAuthor()) return RestResp.fail(ErrorCodeEnum.USER_UN_AUTH);
        ChapterDelReqDto dto = new ChapterDelReqDto();
        dto.setBookId(bookId);
        dto.setChapterNum(chapterNum);
        dto.setAuthorId(UserHolder.getAuthorId());
        return bookAuthorService.deleteBookChapter(dto);
    }

    private boolean requireAuthor() {
        return UserHolder.getAuthorId() != null && UserHolder.getAuthorPenName() != null;
    }
}
