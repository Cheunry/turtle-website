package com.novel.book.feign;

import com.novel.book.dto.resp.BookEsRespDto;
import com.novel.common.constant.ApiRouterConsts;
import com.novel.common.constant.ErrorCodeEnum;
import com.novel.common.resp.RestResp;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;

/** Narrow client used only by projection rebuild/repair jobs. */
@FeignClient(value = "novel-book-service", contextId = "bookRepairClient",
        fallback = BookRepairClient.Fallback.class)
public interface BookRepairClient {

    @GetMapping(ApiRouterConsts.API_INNER_BOOK_URL_PREFIX + "/index-snapshots")
    RestResp<List<BookEsRespDto>> listNextIndexSnapshots(@RequestParam("afterId") Long afterId,
                                                        @RequestParam("limit") Integer limit);

    @Component
    class Fallback implements BookRepairClient {
        @Override
        public RestResp<List<BookEsRespDto>> listNextIndexSnapshots(Long afterId, Integer limit) {
            return RestResp.fail(ErrorCodeEnum.SYSTEM_ERROR);
        }
    }
}
