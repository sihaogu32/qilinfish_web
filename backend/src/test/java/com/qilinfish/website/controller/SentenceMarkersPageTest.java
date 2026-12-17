package com.qilinfish.website.controller;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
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
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * sentence-markers SQ5 (D3, D7, D9): a quote line carries its sentence ids as data-s, and evidence without qualifiers shows
 * no 限定條件 row. Which lines a sentence mark (data-q) keeps is done in qilinfish.js; there is no JS test harness here.
 * Article packages: the test fixtures, copied; test-zh-solo turned into program-cut evidence; test-en-image stays old.
 */
@AutoConfigureTestRestTemplate
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "qilinfish.mail.enabled=false"
})
class SentenceMarkersPageTest {

    static final Path DIR = copyFixtures();

    @DynamicPropertySource
    static void articles(DynamicPropertyRegistry __registry) {
        __registry.add("qilinfish.articles.dir", DIR::toString);
    }

    @AfterAll
    static void removeCopy() throws IOException {
        delete(DIR);
    }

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

    private static Path copyFixtures() {
        try {
            Path src = Path.of("src/test/resources/articles");
            Path dir = Files.createTempDirectory("sq5-articles");
            try (Stream<Path> all = Files.walk(src)) {
                for (Path p : all.toList()) {
                    Path to = dir.resolve(src.relativize(p).toString());
                    if (Files.isDirectory(p)) Files.createDirectories(to);
                    else Files.copy(p, to, StandardCopyOption.REPLACE_EXISTING);
                }
            }
            // the interface of the spec: only cited lines, each with s; the site in publisher; no qualifiers
            Files.writeString(dir.resolve("test-zh-solo/evidence.json"), "{\"evidence\":[{\"id\":\"E1\",\"publisher\":\"example.com\","
                + "\"title\":\"測試報告 2026\",\"date\":\"2026-11-02\",\"quote\":["
                + "{\"s\":\"S2\",\"text\":\"November 2, 2026\",\"translation\":false},"
                + "{\"s\":\"S9\",\"text\":\"One.\",\"translation\":false},"
                + "{\"s\":\"S39–S41\",\"text\":\"Two. Three. Four.\",\"translation\":false}],"
                + "\"note\":null,\"url\":\"https://example.com/a\"}]}", StandardCharsets.UTF_8);
            Path body = dir.resolve("test-zh-solo/body.html");
            String b = Files.readString(body, StandardCharsets.UTF_8);
            String mark = "<sup class=\"cite\" data-e=\"E1\">";
            if (!b.contains(mark)) throw new IllegalStateException(body + " has no " + mark);
            Files.writeString(body, b.replace(mark, "<sup class=\"cite\" data-q=\"E1-S2 E1-S9 E1-S40\" data-e=\"E1\">"), StandardCharsets.UTF_8);
            return dir;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Test
    void quoteLinesCarryTheirSentenceIdsAndNoQualifiersRowShows() {
        String zh = ok("/blog/test-zh-solo");
        assertThat(zh).contains("data-q=\"E1-S2 E1-S9 E1-S40\" data-e=\"E1\"");
        String store = zh.substring(zh.indexOf("<template data-ev-src=\"E1\">"));
        store = store.substring(0, store.indexOf("</template>"));
        assertThat(store).containsSubsequence("<b>example.com</b>", ">原文引句<",
            "<p class=\"ev-line\" data-s=\"S2\">November 2, 2026</p>",
            "<p class=\"ev-line\" data-s=\"S9\">One.</p>",
            "<p class=\"ev-line\" data-s=\"S39–S41\">Two. Three. Four.</p>",
            ">原始網址<");
        assertThat(store).doesNotContain("ev-qual").doesNotContain("限定條件");
    }

    @Test
    void theCanvasCardShowsNoQualifiersRowEither() {
        String map = ok("/blog/test-zh-solo/map");
        String card = map.substring(map.indexOf("id=\"ev-E1\""));
        card = card.substring(0, card.indexOf("</article>"));
        assertThat(card).contains("<p class=\"ev-line\" data-s=\"S39–S41\">Two. Three. Four.</p>");
        assertThat(card).doesNotContain("ev-qual").doesNotContain("限定條件");
    }

    @Test
    void anOldPackageRendersAsBefore() {
        // no s on any line: no data-s attribute, and the 限定條件 row is there
        String en = ok("/en/blog/test-en-image");
        assertThat(en).doesNotContain("data-s=").contains("<p class=\"ev-qual\">");
        assertThat(ok("/en/blog/test-en-image/map")).doesNotContain("data-s=").contains("<p class=\"ev-qual\">");
    }

    private String ok(String __path) {
        ResponseEntity<String> r = http.getForEntity(__path, String.class);
        assertThat(r.getStatusCode()).as(__path).isEqualTo(HttpStatus.OK);
        return r.getBody();
    }
}
