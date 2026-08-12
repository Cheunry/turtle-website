package com.novel.book.config;

import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
@RequiredArgsConstructor
public class BookWebConfig implements WebMvcConfigurer {

    private final BookAuthInterceptor bookAuthInterceptor;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(bookAuthInterceptor)
                .addPathPatterns("/api/author/books/**", "/api/author/books",
                        "/api/front/book/*/comments", "/api/front/book/comments/*");
    }
}
