package com.qilinfish.website.controller;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** blocking-fixes behaviour 9, F9 (BF5): templates/error.html, in the site frame and in the language of the address. */
@AutoConfigureTestRestTemplate
@Import(ErrorPagesTest.Boom.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "qilinfish.articles.dir=src/test/resources/articles", "qilinfish.mail.enabled=false", "spring.mail.host=127.0.0.1"})
class ErrorPagesTest {

    /** Only for this test: a page that fails with an exception. */
    @Controller
    static class Boom {
        @GetMapping("/test-boom")
        public String boom() { throw new IllegalStateException("secret detail"); }
    }

    @Autowired TestRestTemplate rest;

    private ResponseEntity<String> send(HttpMethod __method, String __path, String __body, MediaType __accept) {
        HttpHeaders h = new HttpHeaders();
        h.setAccept(List.of(__accept));
        if (__body != null) h.setContentType(MediaType.APPLICATION_FORM_URLENCODED);
        return rest.exchange(__path, __method, new HttpEntity<>(__body, h), String.class);
    }

    private void assertPage(HttpMethod __method, String __path, String __body, int __status, String __title, String __text) {
        boolean en = __path.startsWith("/en/");
        String lp = en ? "/en" : "";
        ResponseEntity<String> r = send(__method, __path, __body, MediaType.TEXT_HTML);
        assertThat(r.getStatusCode().value()).as(__path).isEqualTo(__status);
        assertThat(r.getBody()).as(__path)
            .contains("<html lang=\"" + (en ? "en" : "zh-Hant-TW") + "\"", "<h1 class=\"qf-title\">" + __title + "</h1>", __text,
                "class=\"qf-nav\"", "class=\"qf-footer\"", "href=\"" + lp + "/products\"", "href=\"" + lp + "/blog\"")
            .doesNotContain("Whitelabel", "secret detail", "Exception", "error.");
    }

    private static final String NOT_FOUND_ZH = "網址可能打錯，或這一頁已經移除。";
    private static final String NOT_FOUND_EN = "The address may be wrong, or the page may have been removed.";
    private static final String OTHER_ZH = "請稍後再試。一直打不開時，請寫信到 qilinfish@qilinfish.com。";
    private static final String OTHER_EN = "Please try again later. If it still does not open, email qilinfish@qilinfish.com.";

    @Test
    void anUnknownAddressShowsTheNotFoundPage() {
        assertPage(HttpMethod.GET, "/no-such-page", null, 404, "找不到這一頁", NOT_FOUND_ZH);
        assertPage(HttpMethod.GET, "/en/no-such-page", null, 404, "Page not found", NOT_FOUND_EN);
        // a Chinese-only article at its English address
        assertPage(HttpMethod.GET, "/en/blog/test-zh-video", null, 404, "Page not found", NOT_FOUND_EN);
    }

    @Test
    void everyOtherErrorShowsTheGeneralPageAndKeepsItsStatus() {
        assertPage(HttpMethod.GET, "/test-boom", null, 500, "這一頁打不開", OTHER_ZH);
        assertPage(HttpMethod.GET, "/en/test-boom", null, 500, "This page could not be opened", OTHER_EN);
        // trunifact-only B2, B3: a POST to a retired page stays 405
        assertPage(HttpMethod.POST, "/products/verify", "a=1", 405, "這一頁打不開", OTHER_ZH);
        assertPage(HttpMethod.POST, "/en/products/verify", "a=1", 405, "This page could not be opened", OTHER_EN);
        assertPage(HttpMethod.POST, "/contact", "name=%FF%FE&email=a", 400, "這一頁打不開", OTHER_ZH);
    }

    @Test
    void aClientThatAsksForJsonStillGetsJson() {
        ResponseEntity<String> r = send(HttpMethod.GET, "/no-such-page", null, MediaType.APPLICATION_JSON);
        assertThat(r.getStatusCode().value()).isEqualTo(404);
        assertThat(r.getHeaders().getContentType().isCompatibleWith(MediaType.APPLICATION_JSON)).isTrue();
        assertThat(r.getBody()).contains("\"status\":404").doesNotContain("<html");
    }
}
