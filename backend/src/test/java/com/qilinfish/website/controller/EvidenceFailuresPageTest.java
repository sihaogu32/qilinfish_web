package com.qilinfish.website.controller;

import com.qilinfish.website.model.EvidenceModel.UrlPart;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.context.MessageSource;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.Locale;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * source-excerpts SE5 (D23): the evidence panel and the canvas card put "· <reason>" after a URL that could not be opened.
 * Article packages: the test fixtures, copied, with "failures" added; never content/.
 */
@AutoConfigureTestRestTemplate
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "qilinfish.mail.enabled=false"
})
class EvidenceFailuresPageTest {

    static final Path DIR = copyFixtures();

    @DynamicPropertySource
    static void articles(DynamicPropertyRegistry __registry) {
        __registry.add("qilinfish.articles.dir", DIR::toString);
    }

    @AfterAll
    static void removeCopy() throws IOException {
        delete(DIR);
    }

    /** Deletes the copy. A link or junction is removed itself, never followed into (Windows reports a junction as "other"). */
    private static void delete(Path __p) throws IOException {
        BasicFileAttributes a = Files.readAttributes(__p, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
        if (a.isDirectory() && !a.isSymbolicLink() && !a.isOther()) {
            try (Stream<Path> in = Files.list(__p)) {
                for (Path c : in.toList()) delete(c);
            }
        }
        Files.delete(__p);
    }

    @Autowired
    TestRestTemplate http;

    @Autowired
    MessageSource messages;

    private static Path copyFixtures() {
        try {
            Path src = Path.of("src/test/resources/articles");
            Path dir = Files.createTempDirectory("se5-articles");
            try (Stream<Path> all = Files.walk(src)) {
                for (Path p : all.toList()) {
                    Path to = dir.resolve(src.relativize(p).toString());
                    if (Files.isDirectory(p)) Files.createDirectories(to);
                    else Files.copy(p, to, StandardCopyOption.REPLACE_EXISTING);
                }
            }
            addFailures(dir.resolve("test-zh-solo/evidence.json"), "\"url\":\"https://example.com/report.pdf（第 3 頁）\"",
                "{\"https://example.com/report.pdf\":\"server-error-503\"}");
            // the second URL of the field has no failure
            addFailures(dir.resolve("test-en-image/evidence.json"), "\"url\":\"https://example.com/report.pdf; news page: https://example.com/news.\"",
                "{\"https://example.com/report.pdf\":\"unknown-404\"}");
            return dir;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void addFailures(Path __file, String __url, String __json) throws IOException {
        String s = Files.readString(__file, StandardCharsets.UTF_8);
        if (!s.contains(__url)) throw new IllegalStateException(__file + " has no " + __url);
        Files.writeString(__file, s.replace(__url, __url + ",\"failures\":" + __json), StandardCharsets.UTF_8);
    }

    @Test
    void thePanelPutsTheReasonAfterTheUrl() {
        assertThat(ok("/blog/test-zh-solo")).containsSubsequence("<template data-ev-src=\"E1\">", ">原始網址<",
            "<a href=\"https://example.com/report.pdf\" rel=\"noopener\" target=\"_blank\">https://example.com/report.pdf</a> · <span class=\"ev-dead\">查核時網站發生錯誤（HTTP 503）</span>（第 3 頁）",
            "</template>");
        String en = ok("/en/blog/test-en-image");
        assertThat(en).contains(
            "<a href=\"https://example.com/report.pdf\" rel=\"noopener\" target=\"_blank\">https://example.com/report.pdf</a> · <span class=\"ev-dead\">Cannot tell (the site may block automated access)</span>; news page: <a href=\"https://example.com/news\" rel=\"noopener\" target=\"_blank\">https://example.com/news</a>.");
        assertThat(en).containsOnlyOnce("ev-dead");
        // an article without failures shows no reason
        assertThat(ok("/blog/test-zh-video")).doesNotContain("ev-dead");
    }

    @Test
    void theCanvasCardPutsTheReasonAfterTheUrl() {
        assertThat(ok("/blog/test-zh-solo/map")).containsSubsequence("id=\"ev-E1\"",
            "https://example.com/report.pdf</a> · <span class=\"ev-dead\">查核時網站發生錯誤（HTTP 503）</span>（第 3 頁）");
        assertThat(ok("/en/blog/test-en-image/map")).containsSubsequence("id=\"ev-E1\"",
            "https://example.com/report.pdf</a> · <span class=\"ev-dead\">Cannot tell (the site may block automated access)</span>; news page:");
    }

    @Test
    void eachCodeReadsAsTheApprovedText() {
        // source-excerpts spec, the D13/D24 table (English wording approved 2026-11-09)
        String[][] rows = {
            {"site-gone", "網站已不存在", "Site no longer exists"},
            {"page-removed", "網頁已移除", "Page has been removed"},
            {"unknown-404", "無法判斷（可能是網站擋程式）", "Cannot tell (the site may block automated access)"},
            {"refused", "網站拒絕程式存取，用瀏覽器可能可以開", "Site refuses automated access; may open in a browser"},
            {"unreachable", "查核時網站連不上", "Site unreachable during check"},
            {"server-error-503", "查核時網站發生錯誤（HTTP 503）", "Site error during check (HTTP 503)"},
            {"server-error-502", "查核時網站發生錯誤（HTTP 502）", "Site error during check (HTTP 502)"},
            {"unknown", "無法判斷", "Cannot tell"},
            {"no-such-code", "無法判斷", "Cannot tell"},
        };
        for (String[] row : rows) {
            UrlPart p = new UrlPart("u", true, row[0]);
            Object[] args = {p.getFailureStatus()};
            assertThat(messages.getMessage(p.getFailureKey(), args, Locale.TRADITIONAL_CHINESE)).as(row[0]).isEqualTo(row[1]);
            assertThat(messages.getMessage(p.getFailureKey(), args, Locale.ENGLISH)).as(row[0]).isEqualTo(row[2]);
        }
    }

    private String ok(String __path) {
        ResponseEntity<String> r = http.getForEntity(__path, String.class);
        assertThat(r.getStatusCode()).as(__path).isEqualTo(HttpStatus.OK);
        return r.getBody();
    }
}
