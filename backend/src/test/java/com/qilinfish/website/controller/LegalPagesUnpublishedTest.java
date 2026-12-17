package com.qilinfish.website.controller;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import static org.assertj.core.api.Assertions.assertThat;

/** paddle-live F9: without a legal name the three pages are not public (404) and no footer links to them. */
@AutoConfigureTestRestTemplate
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "qilinfish.articles.dir=src/test/resources/articles",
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
                    "href=\"/en/terms\"", "href=\"/en/privacy\"", "href=\"/en/refund\"",
                    "footer.terms", "服務條款", "Terms of Service");
        }
    }

    /** trunifact-only B9: the contact link stays in the footer without the legal name; it is the footer's only link span. */
    @Test
    void theFooterStillLinksToTheContactPage() {
        for (String path : new String[] { "/about", "/products/content", "/blog", "/contact" }) {
            for (String p : new String[] { path, "/en" + path }) {
                String footer = http.getForObject(p, String.class).replaceAll("(?s).*(<footer class=\"qf-footer\">.*?</footer>).*", "$1");
                assertThat(footer).as(p).containsOnlyOnce("qf-footer__legal").contains(p.startsWith("/en")
                    ? "<span class=\"qf-footer__legal\"><a href=\"/en/contact\">Contact us</a></span>"
                    : "<span class=\"qf-footer__legal\"><a href=\"/contact\">聯絡我們</a></span>");
            }
        }
    }
}
