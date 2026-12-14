package com.qilinfish.website.controller;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Blog pages over a real server (the /en prefix is a servlet forward, which MockMvc does not follow).
 * Article packages come from the test fixtures, never from content/.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "qilinfish.articles.dir=src/test/resources/articles",
    "qilinfish.survey.db-path=target/test-survey.db",
    "qilinfish.mail.enabled=false"
})
class BlogControllerTest {

    @Autowired
    TestRestTemplate http;

    @LocalServerPort
    int port;

    @Test
    void eachListShowsOnlyItsOwnLanguage() {
        String zh = ok("/blog");
        assertThat(zh).contains("href=\"/blog/test-zh-video\"", "href=\"/blog/test-zh-solo\"",
            "src=\"/articles/test-zh-video/media/hero.jpg\"").doesNotContain("test-en-image");
        String en = ok("/en/blog");
        assertThat(en).contains("href=\"/en/blog/test-en-image\"").doesNotContain("test-zh-video", "test-zh-solo");
    }

    @Test
    void theOtherLanguageUrlIsNotFound() {
        assertThat(status("/en/blog/test-zh-video")).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(status("/blog/test-en-image")).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(status("/blog/no-such-article")).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void articleWithClipPlaysItOverThePicture() {
        String page = ok("/blog/test-zh-video");
        assertThat(page).contains(
            "<video class=\"ab-hero__video\" src=\"/articles/test-zh-video/media/hero.mp4\" poster=\"/articles/test-zh-video/media/hero.jpg\"",
            "<h1 class=\"ab-hero__title\">測試文章：有頁首影片的中文文章</h1>",
            "<img src=\"/articles/test-zh-video/media/fig-1.jpg\"",
            "<meta property=\"og:image\" content=\"http://localhost:" + port + "/articles/test-zh-video/media/hero.jpg\">",
            "<link rel=\"canonical\" href=\"http://localhost:" + port + "/blog/test-zh-video\">",
            "<meta name=\"description\" content=\"網站測試用的中文文章包");
        assertThat(page).doesNotContain("<img class=\"ab-hero__video\"");
    }

    @Test
    void articleWithoutClipShowsThePicture() {
        String page = ok("/en/blog/test-en-image");
        assertThat(page).contains(
            "<img class=\"ab-hero__video\" src=\"/articles/test-en-image/media/hero.jpg\"",
            "<html lang=\"en\"",
            "<link rel=\"canonical\" href=\"http://localhost:" + port + "/en/blog/test-en-image\">",
            "\"inLanguage\": \"en\"");
        assertThat(page).doesNotContain("<video");
    }

    @Test
    void pairedArticlesPointAtEachOther() {
        String zh = ok("/blog/test-zh-video");
        assertThat(zh).contains(
            "<a data-lang=\"en\" href=\"/en/blog/test-en-image\"",
            "<link rel=\"alternate\" hreflang=\"zh-Hant-TW\" href=\"http://localhost:" + port + "/blog/test-zh-video\">",
            "<link rel=\"alternate\" hreflang=\"en\" href=\"http://localhost:" + port + "/en/blog/test-en-image\">");
        String en = ok("/en/blog/test-en-image");
        assertThat(en).contains(
            "<a data-lang=\"zh\" href=\"/blog/test-zh-video\"",
            "<link rel=\"alternate\" hreflang=\"zh-Hant-TW\" href=\"http://localhost:" + port + "/blog/test-zh-video\">",
            "<link rel=\"alternate\" hreflang=\"en\" href=\"http://localhost:" + port + "/en/blog/test-en-image\">");
    }

    @Test
    void unpairedArticleSwitchesToTheOtherList() {
        String page = ok("/blog/test-zh-solo");
        assertThat(page).contains("<a data-lang=\"en\" href=\"/en/blog\"", "<a data-lang=\"zh\" href=\"/blog/test-zh-solo\"")
            .doesNotContain("hreflang=\"en\" href=\"http", "rel=\"alternate\"");
    }

    @Test
    void surveyButtonGoesAtTheEndOfTheArticlesOwnInviteBox() {
        String zh = ok("/blog/test-zh-solo");
        assertThat(zh).containsOnlyOnce("bl-invite").doesNotContain("<aside");
        assertThat(zh).containsPattern("<p>這篇也有提問框。</p>\\s*<a class=\"qf-btn qf-btn--primary\" href=\"/survey/verify\">填寫問卷 <span class=\"arr\">→</span></a>\\s*</div>");
        String en = ok("/en/blog/test-en-image");
        assertThat(en).containsOnlyOnce("bl-invite");
        assertThat(en).containsPattern("<p>Have you run into this\\? This is a test question\\.</p>\\s*<a class=\"qf-btn qf-btn--primary\" href=\"/en/survey/verify\">Take the survey <span class=\"arr\">→</span></a>\\s*</div>\\s*<h2 id=\"refs\">");
    }

    @Test
    void articleWithEvidenceMarksEndsWithTheLineToTheProductPage() {
        String zh = ok("/blog/test-zh-solo");
        assertThat(zh).containsPattern("</div>\\s*<p class=\"bl-sourced\"><a href=\"/products/content\">這篇文章由麒麟魚的內容工具製作，每個事實都附原文，也附上它的限度 <span class=\"arr\">→</span></a></p>\\s*</article>");
        String en = ok("/en/blog/test-en-image");
        assertThat(en).containsPattern("<p class=\"bl-sourced\"><a href=\"/en/products/content\">This article was made with Qilinfish&#39;s content tool: every fact comes with its source and its limits <span class=\"arr\">→</span></a></p>\\s*</article>");
        // after the references list, before the footer (D45)
        assertThat(en).containsSubsequence("<h2 id=\"refs\">", "class=\"bl-sourced\"", "</article>", "<footer");
        // <sup class="cite"> without data-e is not an evidence mark
        assertThat(ok("/blog/test-zh-video")).doesNotContain("bl-sourced", "/products/content");
    }

    @Test
    void evidenceMarksHaveTheirEvidenceOnThePageInTheArticleLanguage() {
        // article-evidence B9–B13: the evidence is on the page in <template> (shown by qilinfish.js); [n] still goes to #r1
        String zh = ok("/blog/test-zh-solo");
        assertThat(zh).contains("<article class=\"bl-post\" data-ev-marks=\"這段話的出處\">",
            "<sup class=\"cite\" data-e=\"E1\"><a href=\"#r1\">[1]</a></sup>", "/js/qilinfish.js?v=20261214-reading");
        assertThat(zh).containsSubsequence("<template data-ev-src=\"E1\">", "<b>測試出版者</b>", "<span>測試報告 2026</span>",
            "<time>2026-11-02</time>", ">原文引句<", "<p class=\"ev-line\">&quot;This is a test quote.&quot;</p>",
            "<p class=\"ev-tr\">這是測試用的引句。</p>", ">限定條件<", "測試用的限定條件：只代表測試資料。", ">原始網址<",
            "<a href=\"https://example.com/report.pdf\" rel=\"noopener\" target=\"_blank\">https://example.com/report.pdf</a>（第 3 頁）",
            "</template>");
        assertThat(zh).doesNotContain("中文：這是測試用的引句");
        String en = ok("/en/blog/test-en-image");
        assertThat(en).contains("data-ev-marks=\"Sources for this passage\"", ">Quote<", ">Qualifiers<", ">Source URL<",
            "<a href=\"https://example.com/news\" rel=\"noopener\" target=\"_blank\">https://example.com/news</a>.");
        assertThat(en).doesNotContain(">原文引句<", "page 3");
        // no evidence marks: no evidence on the page
        assertThat(ok("/blog/test-zh-video")).doesNotContain("data-ev-marks", "<template");
    }

    @Test
    void oldEnglishShadowAiUrlIsGone() throws Exception {
        // article-id D2: old names became article ids with no redirect, so the old English URL is a 404, not a 301
        for (String path : List.of("/en/blog/shadow-ai", "/en/blog/shadow-ai/map")) {
            HttpResponse<Void> r = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER).build().send(
                HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).GET().build(),
                HttpResponse.BodyHandlers.discarding());
            assertThat(r.statusCode()).as(path).isEqualTo(404);
        }
    }

    @Test
    void onlyMediaIsPublic() {
        assertThat(status("/articles/test-zh-video/media/hero.mp4")).isEqualTo(HttpStatus.OK);
        assertThat(status("/articles/test-zh-video/article.json")).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(status("/articles/test-zh-video/body.html")).isEqualTo(HttpStatus.NOT_FOUND);
        // each package's handler is rooted at its media/ folder, so climbing out of it finds nothing
        assertThat(status("/articles/test-zh-video/media/../article.json")).isNotEqualTo(HttpStatus.OK);
        assertThat(status("/articles/test-en-image/media/../../test-zh-video/body.html")).isNotEqualTo(HttpStatus.OK);
        assertThat(status("/articles/no-such-article/media/hero.jpg")).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void canvasPageOpensForEveryArticleInItsOwnLanguageOnly() {
        // article-canvas B1: /map beside every linear page; 404 like the linear page
        assertThat(status("/blog/test-zh-solo/map")).isEqualTo(HttpStatus.OK);
        assertThat(status("/blog/test-zh-video/map")).isEqualTo(HttpStatus.OK);
        assertThat(status("/en/blog/test-en-image/map")).isEqualTo(HttpStatus.OK);
        assertThat(status("/blog/no-such-article/map")).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(status("/en/blog/no-such-article/map")).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(status("/en/blog/test-zh-solo/map")).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(status("/blog/test-en-image/map")).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void canvasPagePointsSearchEnginesAtTheLinearPage() {
        // B2: canonical is the linear page; P8: the same hreflang links as the linear page
        String zh = ok("/blog/test-zh-video/map");
        String linear = ok("/blog/test-zh-video");
        String canonical = "<link rel=\"canonical\" href=\"http://localhost:" + port + "/blog/test-zh-video\">";
        String zhAlt = "<link rel=\"alternate\" hreflang=\"zh-Hant-TW\" href=\"http://localhost:" + port + "/blog/test-zh-video\">";
        String enAlt = "<link rel=\"alternate\" hreflang=\"en\" href=\"http://localhost:" + port + "/en/blog/test-en-image\">";
        assertThat(zh).contains(canonical, zhAlt, enAlt);
        assertThat(linear).contains(canonical, zhAlt, enAlt);
        assertThat(ok("/en/blog/test-en-image/map")).contains(
            "<link rel=\"canonical\" href=\"http://localhost:" + port + "/en/blog/test-en-image\">", zhAlt, enAlt,
            "<a data-lang=\"zh\" href=\"/blog/test-zh-video/map\"");
        // unpaired: no hreflang, like its linear page; the language switch goes to the other list
        assertThat(ok("/blog/test-zh-solo/map"))
            .contains("<link rel=\"canonical\" href=\"http://localhost:" + port + "/blog/test-zh-solo\">", "<a data-lang=\"en\" href=\"/en/blog\"")
            .doesNotContain("rel=\"alternate\"");
    }

    @Test
    void canvasPageIsAnOutlineWithoutJavaScript() {
        // B17: topic → block → fact point → its E-number link; each card once at the foot, linking back.
        // The only scripts are the canvas (AC2) and the view switch (AC3): the outline is all server HTML, so with JavaScript off nothing is missing
        String en = ok("/en/blog/test-en-image/map");
        assertThat(en.split("<script", -1)).hasSize(4);
        assertThat(en).doesNotContain("application/ld+json")
            .contains("<script>document.documentElement.classList.add('cv-js');", "<script src=\"/js/canvas.js?v=", "/js/qilinfish.js").contains("<html lang=\"en\"", ">Read in order</a>", "See the whole",
            "href=\"/en/blog/test-en-image\"");
        assertThat(en).containsSubsequence("class=\"cv-layer0\"",
            "<sup class=\"cite\" data-e=\"E1\" id=\"fact-1\" data-fact=\"1\" data-step=\"1\"><a href=\"#r1\">[1]</a></sup><span class=\"cv-elinks\"><a class=\"cv-elink\" href=\"#ev-E1\">E1</a></span>",
            "<section class=\"cv-topic\" id=\"one\" data-topic=\"one\" data-step=\"2\" data-facts=\"0\">", ">01 · 0 fact points<",
            "data-topic=\"two\" data-step=\"3\"", "<h2 id=\"refs\"", "<article class=\"cv-card ev-item\" id=\"ev-E1\" data-e=\"E1\">",
            ">E1<", "<b>Test Publisher</b>", ">Qualifiers<", "Cited at", "<a class=\"cv-back\" href=\"#fact-1\">↩ 1</a>");
        assertThat(en).containsOnlyOnce("id=\"ev-E1\"").doesNotContain("data-reveal", "<h2 id=\"one\"");
        // the references are not a topic circle (P2); a <sup class="cite"> without data-e is not a fact point
        assertThat(en).doesNotContain("data-topic=\"refs\"").containsOnlyOnce("data-fact=");
        // no H2 at all: everything is layer 0; the survey button stays at the end of the .bl-invite box
        String zh = ok("/blog/test-zh-solo/map");
        assertThat(zh).contains(">逐段閱讀</a>", "全貌閱讀", "id=\"fact-1\"", "id=\"ev-E1\"", "引用處 <a class=\"cv-back\" href=\"#fact-1\">↩ 1</a>").doesNotContain("cv-topic\"");
        assertThat(zh).containsPattern("<p>這篇也有提問框。</p>\\s*<a class=\"qf-btn qf-btn--primary\" href=\"/survey/verify\">填寫問卷 <span class=\"arr\">→</span></a>\\s*</div>");
        // no evidence marks: the page still opens, with no cards
        assertThat(ok("/blog/test-zh-video/map")).contains("data-topic=\"one\"").doesNotContain("class=\"cv-card", "data-fact=");
    }

    @Test
    void canvasPageLoadsTheCanvas() {
        // article-canvas AC2: canvas.css and canvas.js, next to the site stylesheet (P1); the hero picture for layer 0 (P3)
        String zh = ok("/blog/test-zh-video/map");
        assertThat(zh).contains("<link rel=\"stylesheet\" href=\"/css/canvas.css?v=", "<script src=\"/js/canvas.js?v=",
            "/css/qilinfish.css?v=", "data-hero=\"/articles/test-zh-video/media/", "data-ai-note=\"示意畫面 · AI 生成\"");
        assertThat(ok("/css/canvas.css")).contains(".cv-js .cv-topic");
        assertThat(ok("/js/canvas.js")).contains("cv-ready");
    }

    @Test
    void articleWithFactPointsHasTheViewSwitchOnTop() {
        // article-canvas B3: both labels, this view marked; the link is the canvas page (the script adds #<h2 id>, B4)
        assertThat(ok("/blog/test-zh-solo")).contains("<nav class=\"cv-switch\" data-cv-switch=\"linear\" aria-label=\"閱讀方式\">")
            .containsSubsequence("<span class=\"cv-switch__on\" aria-current=\"page\">逐段閱讀</span>",
                "<a class=\"cv-switch__go\" data-cv-to=\"map\" href=\"/blog/test-zh-solo/map\">全貌閱讀</a>", "<header class=\"ab-hero\">")
            .containsOnlyOnce("data-cv-switch=");
        assertThat(ok("/en/blog/test-en-image")).contains("aria-label=\"Reading view\"")
            .containsSubsequence("aria-current=\"page\">Read in order</span>", "data-cv-to=\"map\" href=\"/en/blog/test-en-image/map\">See the whole</a>");
    }

    @Test
    void canvasPageHasTheSameSwitchPointingAtTheLinearPage() {
        // B3: the same switch, the canvas side marked; B4: its link is the linear page, the script adds the topic circle
        assertThat(ok("/blog/test-zh-solo/map")).contains("data-cv-switch=\"map\" aria-label=\"閱讀方式\"")
            .containsSubsequence("<a class=\"cv-switch__go cv-linear\" data-cv-to=\"linear\" href=\"/blog/test-zh-solo\">逐段閱讀</a>",
                "<span class=\"cv-switch__on cv-here\" aria-current=\"page\">全貌閱讀</span>", "<h1>")
            .contains("src=\"/js/qilinfish.js?v=20261214-reading\"");
        assertThat(ok("/en/blog/test-en-image/map"))
            .containsSubsequence("data-cv-to=\"linear\" href=\"/en/blog/test-en-image\">Read in order</a>", "aria-current=\"page\">See the whole</span>");
    }

    @Test
    void articleWithoutFactPointsHasNoViewSwitch() {
        // B20, D16: no switch on either view; /map still opens
        assertThat(ok("/blog/test-zh-video")).doesNotContain("cv-switchbar\"", "data-cv-switch", "class=\"cv-switch");
        assertThat(ok("/blog/test-zh-video/map")).doesNotContain("cv-switchbar\"", "data-cv-switch", "class=\"cv-switch", "/js/qilinfish.js");
    }

    @Test
    void theViewIsNotRemembered() {
        // B5: nothing stored, nothing read; the list still links the linear page
        assertThat(ok("/blog")).contains("href=\"/blog/test-zh-solo\"").doesNotContain("/map\"");
        assertThat(http.getForEntity("/blog/test-zh-solo", String.class).getHeaders().get("Set-Cookie")).isNull();
        String js = ok("/js/qilinfish.js");
        String viewSwitch = js.substring(js.indexOf("function initViewSwitch()"), js.indexOf("document.addEventListener('DOMContentLoaded'"));
        assertThat(viewSwitch).contains("data-cv-switch").doesNotContain("localStorage", "sessionStorage", "document.cookie");
    }

    private String ok(String __path) {
        ResponseEntity<String> r = http.getForEntity(__path, String.class);
        assertThat(r.getStatusCode()).as(__path).isEqualTo(HttpStatus.OK);
        return r.getBody();
    }

    private HttpStatus status(String __path) {
        return HttpStatus.valueOf(http.getForEntity(__path, String.class).getStatusCode().value());
    }
}
