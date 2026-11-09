package com.qilinfish.website.repository;

import com.qilinfish.website.model.EvidenceModel;
import com.qilinfish.website.model.EvidenceModel.UrlPart;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** source-excerpts SE5 (D23): evidence.json "failures" — a URL of the URL field → its failure code. */
class EvidenceFailuresTest {

    @TempDir
    Path dir;

    @BeforeEach
    void copyFixtures() throws IOException {
        try (Stream<Path> all = Files.walk(ArticlePackageRepositoryTest.FIXTURES)) {
            for (Path p : all.toList()) {
                Path to = dir.resolve(ArticlePackageRepositoryTest.FIXTURES.relativize(p).toString());
                if (Files.isDirectory(p)) Files.createDirectories(to);
                else Files.copy(p, to, StandardCopyOption.REPLACE_EXISTING);
            }
        }
    }

    /** Adds "failures" to E1 of test-zh-solo (URL field: https://example.com/report.pdf（第 3 頁）). */
    private void failures(String __json) throws IOException {
        Path f = dir.resolve("test-zh-solo/evidence.json");
        String s = Files.readString(f, StandardCharsets.UTF_8);
        String url = "\"url\":\"https://example.com/report.pdf（第 3 頁）\"";
        assertThat(s).contains(url);
        Files.writeString(f, s.replace(url, url + ",\"failures\":" + __json), StandardCharsets.UTF_8);
    }

    private EvidenceModel e1() throws IOException {
        return new ArticlePackageRepository(dir.toString()).findBySlug("test-zh-solo").orElseThrow().getEvidence().get("E1");
    }

    @Test
    void theFailedUrlCarriesItsCode() throws IOException {
        failures("{\"https://example.com/report.pdf\":\"server-error-503\"}");
        assertThat(e1().getUrlParts()).containsExactly(new UrlPart("https://example.com/report.pdf", true, "server-error-503"),
            new UrlPart("（第 3 頁）", false));
    }

    @Test
    void withoutFailuresNoUrlHasACode() throws IOException {
        assertThat(e1().getUrlParts()).containsExactly(new UrlPart("https://example.com/report.pdf", true),
            new UrlPart("（第 3 頁）", false));
    }

    @Test
    void aFailureForAUrlNotInTheUrlFieldStopsStartUp() throws IOException {
        // a prefix of a link is not the link: the panel could not show it
        failures("{\"https://example.com/report.pdf\":\"refused\",\"https://example.com/report\":\"refused\",\"https://other.example/\":\"refused\"}");
        assertThatThrownBy(() -> new ArticlePackageRepository(dir.toString()))
            .hasMessageContainingAll("test-zh-solo: evidence E1 in evidence.json has no URL https://example.com/report for its failure",
                "URL https://other.example/ for its failure")
            .message().doesNotContain("URL https://example.com/report.pdf for");
    }

    @Test
    void anUnknownCodeDoesNotStopStartUp() throws IOException {
        failures("{\"https://example.com/report.pdf\":\"gone\"}");
        assertThat(e1().getUrlParts().get(0).getFailureKey()).isEqualTo("blog.ev.fail.unknown");
    }

    @Test
    void eachCodeHasItsTextKey() {
        assertThat(new UrlPart("u", true, "site-gone").getFailureKey()).isEqualTo("blog.ev.fail.site-gone");
        assertThat(new UrlPart("u", true, "page-removed").getFailureKey()).isEqualTo("blog.ev.fail.page-removed");
        assertThat(new UrlPart("u", true, "unknown-404").getFailureKey()).isEqualTo("blog.ev.fail.unknown-404");
        assertThat(new UrlPart("u", true, "refused").getFailureKey()).isEqualTo("blog.ev.fail.refused");
        assertThat(new UrlPart("u", true, "unreachable").getFailureKey()).isEqualTo("blog.ev.fail.unreachable");
        assertThat(new UrlPart("u", true, "unknown").getFailureKey()).isEqualTo("blog.ev.fail.unknown");
        UrlPart server = new UrlPart("u", true, "server-error-503");
        assertThat(server.getFailureKey()).isEqualTo("blog.ev.fail.server-error");
        assertThat(server.getFailureStatus()).isEqualTo("503");
        // not a code the site knows: Cannot tell
        for (String code : new String[] {"gone", "server-error-", "server-error-5xx", "server-error-5030", "unknown-403"}) {
            UrlPart p = new UrlPart("u", true, code);
            assertThat(p.getFailureKey()).as(code).isEqualTo("blog.ev.fail.unknown");
            assertThat(p.getFailureStatus()).as(code).isNull();
        }
        assertThat(new UrlPart("u", true).getFailureKey()).isNull();
    }
}
