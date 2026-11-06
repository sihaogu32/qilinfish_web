package com.qilinfish.website.controller;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * article-canvas B3, B20 on the real article packages (content/articles, the site's own copy):
 * solo-trust and ai-handover have fact points and show the view switch; shadow-ai and shadow-ai-en have none,
 * show no switch, and their canvas page still opens.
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
    void shadowAiHasNoFactPointAndNoSwitch() {
        assertThat(ok("/blog/shadow-ai")).doesNotContain("data-cv-switch");
        assertThat(ok("/en/blog/shadow-ai-en")).doesNotContain("data-cv-switch");
        assertThat(ok("/blog/shadow-ai/map")).doesNotContain("data-cv-switch").contains("data-topic=\"what\"");
        assertThat(ok("/en/blog/shadow-ai-en/map")).doesNotContain("data-cv-switch");
    }

    private String ok(String __path) {
        ResponseEntity<String> r = http.getForEntity(__path, String.class);
        assertThat(r.getStatusCode()).as(__path).isEqualTo(HttpStatus.OK);
        return r.getBody();
    }
}
