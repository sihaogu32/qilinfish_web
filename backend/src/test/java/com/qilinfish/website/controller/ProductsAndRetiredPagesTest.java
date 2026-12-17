package com.qilinfish.website.controller;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static org.assertj.core.api.Assertions.assertThat;

/** /products, the retired pages and the about page (trunifact-only B1, B2, B3, B5). */
@AutoConfigureTestRestTemplate
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "qilinfish.articles.dir=src/test/resources/articles",
    "qilinfish.mail.enabled=false"
})
class ProductsAndRetiredPagesTest {

    /** Does not follow redirects. */
    static final HttpClient RAW = HttpClient.newHttpClient();

    /** The retired addresses (B2, B3), each also with a query string. */
    static final String[] RETIRED = { "/products/verify", "/survey", "/survey/verify", "/survey/content",
        "/products/verify?x=1", "/survey?pick=verify", "/survey/verify?pick=verify", "/survey/content?pick=content&a=b" };

    @Autowired
    TestRestTemplate http;

    /** B1 (D12): /products goes to the Trunifact product page of the same language (302), with or without a query string, query dropped. */
    @Test
    void productsGoesToTheProductPage() throws Exception {
        for (String prefix : new String[] { "", "/en" }) {
            for (String path : new String[] { "/products", "/products?x=1", "/products?pick=content&a=b" }) {
                HttpResponse<Void> get = RAW.send(HttpRequest.newBuilder(uri(prefix + path)).build(), HttpResponse.BodyHandlers.discarding());
                assertThat(get.statusCode()).as(prefix + path).isEqualTo(302);
                URI to = uri(prefix + path).resolve(get.headers().firstValue("Location").orElseThrow());
                assertThat(to.getPath()).as(prefix + path).isEqualTo(prefix + "/products/content");
                assertThat(to.getQuery()).as(prefix + path).isNull();
            }
            // the product page itself is unchanged: following the redirect gives exactly its page
            assertThat(end(prefix + "/products")).isEqualTo(ok(prefix + "/products/content"));
        }
    }

    /** B2, B3: GET goes to /products of the same language (302, F6), with or without a query string; POST answers 405. */
    @Test
    void retiredPagesGoToTheProductsPageAndTakeNoAnswers() throws Exception {
        for (String prefix : new String[] { "", "/en" }) {
            for (String path : RETIRED) {
                URI uri = uri(prefix + path);
                HttpResponse<Void> get = RAW.send(HttpRequest.newBuilder(uri).build(), HttpResponse.BodyHandlers.discarding());
                assertThat(get.statusCode()).as(prefix + path).isEqualTo(302);
                URI to = uri.resolve(get.headers().firstValue("Location").orElseThrow());
                assertThat(to.getPath()).as(prefix + path).isEqualTo(prefix + "/products");
                assertThat(to.getQuery()).as(prefix + path).isNull();
                HttpResponse<Void> post = RAW.send(HttpRequest.newBuilder(uri)
                        .header("Content-Type", "application/x-www-form-urlencoded")
                        .POST(HttpRequest.BodyPublishers.ofString("name=x&company=y&contact=z%40example.com")).build(),
                    HttpResponse.BodyHandlers.discarding());
                assertThat(post.statusCode()).as("POST " + prefix + path).isEqualTo(405);
                // F6: then on to the product page through /products; two hops, no loop
                assertThat(end(prefix + path)).as(prefix + path).isEqualTo(ok(prefix + "/products/content"));
            }
        }
    }

    /** B5: paragraph 4 names Trunifact, paragraph 5 and the small "also" line are gone, the button goes to /products. */
    @Test
    void aboutPageNamesTrunifactAndLinksToTheProductsPage() {
        String zh = ok("/about");
        assertThat(zh).contains("<p>所以我們做了 Trunifact，讓 AI 的結果可以被檢查，人要監督也比較省力，出了事也查得到根據。</p>",
            "<a class=\"qf-btn qf-btn--primary\" href=\"/products\">看 Trunifact <span class=\"arr\">→</span></a>");
        assertThat(story(zh)).hasSize(4);
        assertThat(story(zh).get(3)).isEqualTo("所以我們做了 Trunifact，讓 AI 的結果可以被檢查，人要監督也比較省力，出了事也查得到根據。");
        assertThat(zh).doesNotContain("我們在做一個工具", "這就是我們做問卷的原因", "問卷", "說說您那一次", "ab-also", "Web 開發", "→ 聯絡我們");

        String en = ok("/en/about");
        assertThat(en).contains("<p>So we built Trunifact, which lets AI results be checked, makes human oversight less laborious, and leaves a basis you can trace when something goes wrong.</p>",
            "<a class=\"qf-btn qf-btn--primary\" href=\"/en/products\">See Trunifact <span class=\"arr\">→</span></a>");
        assertThat(story(en)).hasSize(4);
        assertThat(en).doesNotContain("we are building a tool", "running a survey", "Tell us about that time", "ab-also", "→ Contact us",
            "Illustrative · AI-generated");
        assertThat(en.toLowerCase()).doesNotContain("survey", "web development");
    }

    /** B8 outside the blog (the blog pages are TO2's): no link to a retired page, no survey or web-development wording. */
    @Test
    void noPageLinksToTheRetiredPagesOrOffersWebDevelopment() {
        for (String path : new String[] { "/", "/about", "/products/content", "/cases", "/contact", "/resources" }) {
            assertThat(ok(path)).as(path).doesNotContain("/survey", "/products/verify", "Web 開發", "填寫問卷", "問卷", "說說您");
            String en = ok("/en" + (path.equals("/") ? "" : path));
            assertThat(en).as("/en" + path).doesNotContain("/survey", "/products/verify", "Take the survey", "Tell us about that time");
            assertThat(en.toLowerCase()).as("/en" + path).doesNotContain("web development", "survey");
        }
    }

    @Test
    void noUntranslatedKey() {
        assertThat(ok("/about")).doesNotContainPattern("[#>\"\\s]about\\.[a-z]");
        assertThat(ok("/en/about")).doesNotContainPattern("[#>\"\\s]about\\.[a-z]");
    }

    /** The paragraphs of the about page's "why we do this" section. */
    private static java.util.List<String> story(String __html) {
        String box = __html.replaceAll("(?s).*<div class=\"ab-story\">(.*?)</div>.*", "$1");
        return java.util.regex.Pattern.compile("<p>(.*?)</p>").matcher(box).results().map(m -> m.group(1)).toList();
    }

    URI uri(String __path) {
        return URI.create(http.getRootUri() + __path);
    }

    /** Follows redirects by hand (at most 3 hops) and returns the body of the page it ends on, which must answer 200. */
    String end(String __path) throws Exception {
        URI at = uri(__path);
        for (int hop = 0; hop <= 3; hop++) {
            HttpResponse<String> r = RAW.send(HttpRequest.newBuilder(at).build(), HttpResponse.BodyHandlers.ofString());
            if (r.statusCode() == 200) return r.body();
            assertThat(r.statusCode()).as(at.toString()).isEqualTo(302);
            at = at.resolve(r.headers().firstValue("Location").orElseThrow());
        }
        throw new AssertionError(__path + ": more than 3 redirects");
    }

    private String ok(String __path) {
        ResponseEntity<String> r = http.getForEntity(__path, String.class);
        assertThat(r.getStatusCode()).as(__path).isEqualTo(HttpStatus.OK);
        return r.getBody();
    }
}
