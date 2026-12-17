package com.qilinfish.website.controller;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/** The navigation bar (fragments/layout.html :: navbar): no survey item (spec B28). */
@AutoConfigureTestRestTemplate
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "qilinfish.articles.dir=src/test/resources/articles",
    "qilinfish.mail.enabled=false"
})
class NavbarTest {

    static final Pattern NAV = Pattern.compile("<nav class=\"qf-nav\">.*?</nav>", Pattern.DOTALL);

    @Autowired
    TestRestTemplate http;

    @Test
    void noSurveyItemInTheNavigationBar() {
        for (String path : new String[] { "/about", "/en/about", "/products/content", "/en/products/content" }) {
            // the language switch links to this same page, so it is left out
            String nav = nav(path).replaceAll("(?s)<span class=\"qf-nav__lang\">.*?</span>", "");
            assertThat(nav).as(path).doesNotContain("填寫問卷", "Take the survey", "nav.survey", "/survey");
        }
    }

    String nav(String __path) {
        ResponseEntity<String> r = http.getForEntity(__path, String.class);
        assertThat(r.getStatusCode()).as(__path).isEqualTo(HttpStatus.OK);
        Matcher m = NAV.matcher(r.getBody());
        assertThat(m.find()).as(__path + " has a navigation bar").isTrue();
        return m.group();
    }
}
