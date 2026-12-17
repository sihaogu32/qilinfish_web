package com.qilinfish.website.controller;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import org.jsoup.Jsoup;
import org.jsoup.select.Elements;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * article-canvas B3 on the real article packages (content/articles, the site's own copy):
 * all four articles (58896b5f, 09df222c, 45eae31e, 51193b5b) have fact points and show the view switch
 * on both views. 45eae31e and 51193b5b got their markers in CompanyofOne shadow-ai-markers (2026-11-06).
 * B20 (no fact point, no switch) is covered by
 * {@link BlogControllerTest#articleWithoutFactPointsHasNoViewSwitch()} on the test-zh-video fixture.
 * Article ids replaced the old names (CompanyofOne article-id, spec 搬遷對照); the old URLs are 404 (D2).
 */
@AutoConfigureTestRestTemplate
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "qilinfish.articles.dir=../content/articles",
    "qilinfish.mail.enabled=false",
    "qilinfish.legal.name=（測試用名稱）"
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

    /**
     * trunifact-only B8 (and B6 on the real packages): every page reachable from the nav, in both languages
     * (blog lists, articles and their map pages, legal pages included), has no link to a retired page,
     * shows no article question box and has no web-development line. The question texts come from the packages' own body.html.
     */
    @Test
    void noPageLinksToRetiredPagesShowsTheQuestionBoxOrOffersWebDevelopment() throws IOException {
        List<String> questions = new ArrayList<>();
        try (Stream<Path> dirs = Files.list(Path.of("../content/articles"))) {
            for (Path d : dirs.filter(Files::isDirectory).toList()) {
                Elements box = Jsoup.parse(Files.readString(d.resolve("body.html"), StandardCharsets.UTF_8)).select(".bl-invite");
                assertThat(box).as(d.toString()).hasSize(1);
                questions.add(box.text());
            }
        }
        assertThat(questions).hasSize(4).allSatisfy(q -> assertThat(q).isNotBlank());

        Pattern href = Pattern.compile("href=\"(/[^\"#?]*)");
        Pattern retired = Pattern.compile("href=\"(/en)?/(survey|products/verify)(?=[\"/?#])");
        Deque<String> todo = new ArrayDeque<>(List.of("/about", "/en/about", "/cases", "/en/cases", "/resources", "/en/resources"));
        Set<String> seen = new LinkedHashSet<>(todo);
        while (!todo.isEmpty()) {
            String path = todo.poll();
            String html = ok(path);
            String text = Jsoup.parse(html).text();
            assertThat(html).as(path).doesNotContainPattern(retired.pattern()).doesNotContain("bl-invite");
            assertThat(text).as(path).doesNotContain(questions.toArray(String[]::new)).doesNotContain("Web 開發", "專案設計");
            assertThat(text.toLowerCase()).as(path).doesNotContain("web development", "project design");
            Matcher m = href.matcher(html);
            while (m.find()) {
                String to = m.group(1).length() > 1 ? m.group(1).replaceAll("/$", "") : m.group(1);
                if (to.startsWith("//") || to.matches("/(css|js|media|articles)/.*") || to.equals("/") || to.equals("/en")) continue;
                if (seen.add(to)) todo.add(to);
            }
        }
        // /products and /en/products answer 302 to the product page (B1); ok() follows the redirect and needs 200 at the end
        assertThat(seen).contains("/products", "/en/products", "/products/content", "/en/products/content", "/blog", "/en/blog",
            "/blog/58896b5f", "/blog/58896b5f/map", "/blog/45eae31e", "/blog/45eae31e/map",
            "/en/blog/09df222c", "/en/blog/09df222c/map", "/en/blog/51193b5b", "/en/blog/51193b5b/map",
            "/contact", "/en/contact", "/privacy", "/en/privacy", "/terms", "/en/terms", "/refund", "/en/refund");
    }

    private String ok(String __path) {
        ResponseEntity<String> r = http.getForEntity(__path, String.class);
        assertThat(r.getStatusCode()).as(__path).isEqualTo(HttpStatus.OK);
        return r.getBody();
    }
}
