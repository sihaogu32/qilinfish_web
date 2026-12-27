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

/** The navigation bar (fragments/layout.html :: navbar): no survey item (spec B28); names and marks (interface-polish behaviour 31). */
@AutoConfigureTestRestTemplate
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "qilinfish.articles.dir=src/test/resources/articles",
    "qilinfish.mail.enabled=false"
})
class NavbarTest {

    static final Pattern NAV = Pattern.compile("<nav class=\"qf-nav\"[^>]*>.*?</nav>", Pattern.DOTALL);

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

    /** interface-polish behaviour 31: the bar has a name, its first link skips to the page's text, and the link of the open page is marked. */
    @Test
    void theBarHasANameASkipLinkAndMarksTheOpenPage() {
        for (String lp : new String[] { "", "/en" }) {
            String label = lp.isEmpty() ? "主選單" : "Main", skip = lp.isEmpty() ? "跳到內文" : "Skip to content";
            for (String page : new String[] { "/about", "/products/content", "/blog", "/contact" }) {
                String html = http.getForObject(lp + page, String.class), nav = nav(lp + page);
                assertThat(nav).as(lp + page).startsWith("<nav class=\"qf-nav\" aria-label=\"" + label + "\">");
                assertThat(nav.indexOf("<a class=\"qf-skip\" href=\"#main\">" + skip + "</a>")).as(lp + page).isPositive().isEqualTo(nav.indexOf("<a "));
                assertThat(html).as(lp + page).containsOnlyOnce("id=\"main\"").contains("<main id=\"main\"");
                // the menu link of the open page, and nothing else in the menu; the contact page is not in the menu
                String menu = nav.replaceAll("(?s)<span class=\"qf-nav__lang\">.*?</span>", "");
                Matcher current = Pattern.compile("<a href=\"([^\"]*)\"[^>]*aria-current=\"page\"").matcher(menu);
                if (page.equals("/contact")) assertThat(menu).doesNotContain("aria-current");
                else {
                    assertThat(current.find()).as(lp + page).isTrue();
                    assertThat(lp + page).startsWith(current.group(1));
                    assertThat(menu).as(lp + page).containsOnlyOnce("aria-current");
                }
            }
            assertThat(http.getForObject(lp + "/blog", String.class)).contains("<h2>").doesNotContain("<b>");
        }
        // one article: its link in the menu is the section, not this page
        assertThat(nav("/blog/test-zh-video")).contains("aria-current=\"true\"").doesNotContain("aria-current=\"page\"");
    }

    /** interface-polish behaviour 23: the script starts the film (it knows about reduced motion), not the browser. */
    @Test
    void theAboutFilmDoesNotStartByItself() {
        assertThat(http.getForObject("/about", String.class)).contains("data-sv-play").doesNotContain("autoplay");
    }

    /** interface-polish behaviours 36, 40, 41: no small label above a page title, a button on the first screen, no 01-03; WHAT, WHY, WAY stay. */
    @Test
    void noLabelAboveThePageTitle() {
        for (String page : new String[] { "/about", "/blog", "/contact", "/cases", "/resources", "/blog/test-zh-video", "/en/about", "/en/blog/test-en-image" }) {
            String html = http.getForObject(page, String.class);
            assertThat(html.substring(html.indexOf("<main"), html.indexOf("<h1"))).as(page).doesNotContain("eyebrow", "sv-eb", "//");
        }
        String about = http.getForObject("/about", String.class);
        assertThat(about.split("看 Trunifact", -1)).hasSize(3);
        assertThat(about.substring(about.indexOf("<h1"), about.indexOf("</header>"))).contains("href=\"/products\"", "看 Trunifact");
        assertThat(about.split("class=\"qf-eyebrow\"", -1)).hasSize(4);
        assertThat(about).contains("<ul class=\"ab-way\">").doesNotContain(">01<", ">02<", ">03<");
        // an article: the way back and the date come after the title
        assertThat(http.getForObject("/blog/test-zh-video", String.class)).containsSubsequence("<h1", "class=\"bl-back\" href=\"/blog\"", "class=\"bl-date\"", "class=\"st-lede\"");
    }

    String nav(String __path) {
        ResponseEntity<String> r = http.getForEntity(__path, String.class);
        assertThat(r.getStatusCode()).as(__path).isEqualTo(HttpStatus.OK);
        Matcher m = NAV.matcher(r.getBody());
        assertThat(m.find()).as(__path + " has a navigation bar").isTrue();
        return m.group();
    }
}
