package com.qilinfish.website.controller;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import static org.assertj.core.api.Assertions.assertThat;

/** paddle-live F9: without a legal name the three pages are not public (404) and no footer links to them. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "qilinfish.articles.dir=src/test/resources/articles",
    "qilinfish.survey.db-path=target/test-survey.db",
    "qilinfish.mail.enabled=false",
    "qilinfish.legal.name=   "
})
class LegalPagesUnpublishedTest {

    @Autowired
    TestRestTemplate http;

    @Test
    void allSixPagesAre404() {
        for (String path : new String[] { "/terms", "/privacy", "/refund", "/en/terms", "/en/privacy", "/en/refund" }) {
            assertThat(http.getForEntity(path, String.class).getStatusCode()).as(path).isEqualTo(HttpStatus.NOT_FOUND);
        }
    }

    @Test
    void noFooterLinksToThem() {
        for (String path : new String[] { "/about", "/en/about", "/blog", "/en/blog", "/contact", "/en/contact" }) {
            ResponseEntity<String> r = http.getForEntity(path, String.class);
            assertThat(r.getStatusCode()).as(path).isEqualTo(HttpStatus.OK);
            assertThat(r.getBody()).as(path).contains("<footer class=\"qf-footer\">")
                .doesNotContain("href=\"/terms\"", "href=\"/privacy\"", "href=\"/refund\"",
                    "href=\"/en/terms\"", "href=\"/en/privacy\"", "href=\"/en/refund\"", "qf-footer__legal");
        }
    }
}
