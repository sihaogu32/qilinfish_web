package com.qilinfish.website.controller;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * article-canvas B3 on the real article packages (content/articles, the site's own copy):
 * all four articles (solo-trust, ai-handover, shadow-ai, shadow-ai-en) have fact points and show the view switch
 * on both views. shadow-ai and shadow-ai-en got their markers in CompanyofOne shadow-ai-markers (2026-11-06).
 * B20 (no fact point, no switch) is covered by
 * {@link BlogControllerTest#articleWithoutFactPointsHasNoViewSwitch()} on the test-zh-video fixture.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "qilinfish.articles.dir=../content/articles",
    "qilinfish.survey.db-path=target/test-survey.db",
    "qilinfish.mail.enabled=false",
    "qilinfish.demo.zh=solo-trust:E10",
    "qilinfish.demo.en=ai-handover:E12"
})
class BlogViewSwitchRealContentTest {

    @Autowired
    TestRestTemplate http;

    @Test
    void articlesWithFactPointsShowTheSwitch() {
        assertThat(ok("/blog/solo-trust")).contains("data-cv-to=\"map\" href=\"/blog/solo-trust/map\">全貌閱讀</a>");
        assertThat(ok("/blog/solo-trust/map")).contains("data-cv-to=\"linear\" href=\"/blog/solo-trust\">逐段閱讀</a>");
        assertThat(ok("/en/blog/ai-handover")).contains("data-cv-to=\"map\" href=\"/en/blog/ai-handover/map\">");
    }

    @Test
    void shadowAiNowHasFactPointsAndTheSwitch() {
        assertThat(ok("/blog/shadow-ai")).contains("data-cv-to=\"map\" href=\"/blog/shadow-ai/map\">全貌閱讀</a>");
        assertThat(ok("/blog/shadow-ai/map")).contains("data-cv-to=\"linear\" href=\"/blog/shadow-ai\">逐段閱讀</a>")
            .contains("data-topic=\"what\"");
        assertThat(ok("/en/blog/shadow-ai-en")).contains("data-cv-to=\"map\" href=\"/en/blog/shadow-ai-en/map\">");
        assertThat(ok("/en/blog/shadow-ai-en/map")).contains("data-cv-to=\"linear\"");
    }

    private String ok(String __path) {
        ResponseEntity<String> r = http.getForEntity(__path, String.class);
        assertThat(r.getStatusCode()).as(__path).isEqualTo(HttpStatus.OK);
        return r.getBody();
    }
}
