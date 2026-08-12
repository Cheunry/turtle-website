package com.novel.book.controller.front;

import com.novel.book.dto.req.BookCommentReqDto;
import com.novel.book.service.BookReadService;
import com.novel.common.auth.UserHolder;
import com.novel.common.resp.RestResp;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/front/book")
public class FrontBookCommentCommandController {

    private final BookReadService bookReadService;

    @PostMapping("/{bookId}/comments")
    public RestResp<Void> createComment(@PathVariable Long bookId, @Valid @RequestBody BookCommentReqDto dto) {
        dto.setBookId(bookId);
        dto.setUserId(UserHolder.getUserId());
        return bookReadService.saveComment(dto);
    }

    @PutMapping("/comments/{commentId}")
    public RestResp<Void> updateComment(@PathVariable Long commentId, @RequestBody BookCommentReqDto dto) {
        dto.setCommentId(commentId);
        dto.setUserId(UserHolder.getUserId());
        return bookReadService.updateComment(dto);
    }

    @DeleteMapping("/comments/{commentId}")
    public RestResp<Void> deleteComment(@PathVariable Long commentId) {
        BookCommentReqDto dto = new BookCommentReqDto();
        dto.setCommentId(commentId);
        dto.setUserId(UserHolder.getUserId());
        return bookReadService.deleteComment(dto);
    }
}
