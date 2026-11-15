package com.qilinfish.website.controller;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * article-canvas B3 on the real article packages (content/articles, the site's own copy):
 * all four articles (58896b5f, 09df222c, 45eae31e, 51193b5b) have fact points and show the view switch
 * on both views. 45eae31e and 51193b5b got their markers in CompanyofOne shadow-ai-markers (2026-11-06).
 * B20 (no fact point, no switch) is covered by
 * {@link BlogControllerTest#articleWithoutFactPointsHasNoViewSwitch()} on the test-zh-video fixture.
 * Article ids replaced the old names (CompanyofOne article-id, spec 搬遷對照); the old URLs are 404 (D2).
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "qilinfish.articles.dir=../content/articles",
    "qilinfish.survey.db-path=target/test-survey.db",
    "qilinfish.mail.enabled=false",
    "qilinfish.demo.zh=58896b5f:E10",
    "qilinfish.demo.en=09df222c:E12"
})
class BlogViewSwitchRealContentTest {

    @Autowired
    TestRestTemplate http;

    @Test
    void articlesWithFactPointsShowTheSwitch() {
        assertThat(ok("/blog/58896b5f")).contains("data-cv-to=\"map\" href=\"/blog/58896b5f/map\">全貌閱讀</a>");
        assertThat(ok("/blog/58896b5f/map")).contains("data-cv-to=\"linear\" href=\"/blog/58896b5f\">逐段閱讀</a>");
        assertThat(ok("/en/blog/09df222c")).contains("data-cv-to=\"map\" href=\"/en/blog/09df222c/map\">");
    }

    @Test
    void shadowAiNowHasFactPointsAndTheSwitch() {
        assertThat(ok("/blog/45eae31e")).contains("data-cv-to=\"map\" href=\"/blog/45eae31e/map\">全貌閱讀</a>");
        assertThat(ok("/blog/45eae31e/map")).contains("data-cv-to=\"linear\" href=\"/blog/45eae31e\">逐段閱讀</a>")
            .contains("data-topic=\"what\"");
        assertThat(ok("/en/blog/51193b5b")).contains("data-cv-to=\"map\" href=\"/en/blog/51193b5b/map\">");
        assertThat(ok("/en/blog/51193b5b/map")).contains("data-cv-to=\"linear\"");
    }

    @Test
    void oldNamesAreGone() {
        for (String path : List.of("/blog/shadow-ai", "/en/blog/shadow-ai", "/en/blog/shadow-ai-en", "/blog/solo-trust",
                "/en/blog/ai-handover", "/blog/solo-trust/map", "/en/blog/shadow-ai-en/map")) {
            assertThat(http.getForEntity(path, String.class).getStatusCode()).as(path).isEqualTo(HttpStatus.NOT_FOUND);
        }
    }

    private String ok(String __path) {
        ResponseEntity<String> r = http.getForEntity(__path, String.class);
        assertThat(r.getStatusCode()).as(__path).isEqualTo(HttpStatus.OK);
        return r.getBody();
    }
}
