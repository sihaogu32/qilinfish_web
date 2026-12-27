package com.qilinfish.website.controller;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * blocking-fixes behaviour 10, D9, F18 (BF6): blocks that fade in and bars that grow are hidden only under html.js, which the
 * page takes off again when qilinfish.js did not run. No browser here: this checks that the three parts are in place.
 */
@AutoConfigureTestRestTemplate
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "qilinfish.articles.dir=src/test/resources/articles", "qilinfish.mail.enabled=false"})
class RevealGuardTest {

    private static final Path RES = Path.of("src/main/resources");

    @Autowired TestRestTemplate rest;

    private static String read(Path __file) throws Exception {
        return Files.readString(__file, StandardCharsets.UTF_8).replace("\r\n", "\n");
    }

    @Test
    void everyPageWithRevealBlocksHasTheGuardBeforeTheStylesheet() {
        for (String path : List.of("/about", "/en/about", "/contact", "/cases", "/resources", "/blog/test-zh-video", "/en/blog/test-en-image")) {
            String html = rest.getForObject(path, String.class);
            assertThat(html).as(path).contains("data-reveal", "if (!window.qfShown) c.remove('js');", "setTimeout(check, 4000);", "/js/qilinfish.js?v=");
            assertThat(html.split("c\\.add\\('js'\\)", -1)).as(path).hasSize(2);   // once
            assertThat(html.indexOf("c.add('js')")).as(path).isLessThan(html.indexOf("/css/qilinfish.css"));
        }
    }

    @Test
    void theStylesheetHidesOnlyUnderHtmlJs() throws Exception {
        String css = read(RES.resolve("static/css/qilinfish.css")).replaceAll("(?s)/\\*.*?\\*/", "");
        assertThat(css).contains(":where(.js) [data-reveal] {", ":where(.js) .sv-bar__t i { transform: scaleX(0); }");
        // every rule about a [data-reveal] block or a bar that hides or moves it
        Matcher rule = Pattern.compile("([^{}]+)\\{([^{}]*)}").matcher(css);
        while (rule.find()) {
            String selector = rule.group(1).trim(), body = rule.group(2);
            if (!selector.contains("[data-reveal]") && !selector.contains(".sv-bar__t i")) continue;
            if (body.matches("(?s).*(opacity:\\s*0\\s*;|scaleX\\(0\\)|translateY\\().*")) assertThat(selector).startsWith(":where(.js) ");
        }
    }

    @Test
    void theScriptReportsAfterItsWholeSetup() throws Exception {
        String js = read(RES.resolve("static/js/qilinfish.js"));
        String setup = js.substring(js.lastIndexOf("document.addEventListener('DOMContentLoaded'"));
        assertThat(js.split("window\\.qfShown = true;", -1)).hasSize(2);   // once
        assertThat(setup.lastIndexOf("init")).isPositive().isLessThan(setup.indexOf("window.qfShown = true;"));
    }

    /** interface-polish behaviour 33: the fonts' stylesheet does not hold the page back, and without JavaScript it still loads. */
    @Test
    void theFontsStylesheetDoesNotHoldThePageBack() {
        for (String path : List.of("/about", "/en/products/content", "/blog", "/contact", "/blog/test-zh-video", "/blog/test-zh-video/map")) {
            String html = rest.getForObject(path, String.class);
            Matcher link = Pattern.compile("<link[^>]*fonts\\.googleapis\\.com/css2[^>]*>").matcher(html.replaceAll("(?s)<noscript>.*?</noscript>", ""));
            assertThat(link.find()).as(path).isTrue();
            assertThat(link.group()).as(path).contains("media=\"print\"", "onload=\"this.media='all'\"", "Inter:wght@400..900", "Noto+Sans+TC:wght@400..900");
            assertThat(link.find()).as(path).isFalse();
            assertThat(html).as(path).containsOnlyOnce("<noscript><link rel=\"stylesheet\" href=\"https://fonts.googleapis.com/css2?");
        }
    }

    /** interface-polish behaviour 29: no text under 12px, except the navbar links from 360 to 389px (landing-page F11). */
    @Test
    void noTextIsSmallerThan12px() throws Exception {
        List<String> small = new java.util.ArrayList<>();
        try (Stream<Path> files = Files.walk(RES)) {
            for (Path f : files.filter(p -> p.toString().matches(".*\\.(css|html)")).toList())
                for (String line : read(f).split("\n"))
                    if (Pattern.compile("font-size:\\s*(\\d|1[01])(\\.\\d+)?px").matcher(line).find()) small.add(f.getFileName() + ": " + line.trim());
        }
        assertThat(small).containsExactly("qilinfish.css: .qf-nav__menu a { padding: 6px 5px; font-size: 11px; letter-spacing: 0; }");
    }

    /** TR173: a cached old qilinfish.js never sets qfShown, so the fade would be lost; these pages must ask for a new address. */
    @Test
    void everyTemplateWithRevealBlocksAsksForTheScriptByVersion() throws Exception {
        try (Stream<Path> files = Files.walk(RES.resolve("templates"))) {
            for (Path f : files.filter(p -> p.toString().endsWith(".html")).toList()) {
                String html = read(f).replaceAll("(?s)<!--.*?-->", "");
                if (html.contains(" data-reveal") || f.endsWith("blog/article.html"))
                    assertThat(html).as(f.toString()).contains("@{/js/qilinfish.js(v='");
            }
        }
    }
}
