package com.qilinfish.website.controller;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * paddle-live behaviours 18–21 with the legal name set (PL6): the three pages in both languages, their sections,
 * the Paddle reseller sentence, the sentences the spec says not to write, and the footer links on every page.
 * The name is an obvious test fixture; the real one is supplied by the owner (F9).
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "qilinfish.articles.dir=src/test/resources/articles",
    "qilinfish.survey.db-path=target/test-survey.db",
    "qilinfish.mail.enabled=false",
    "qilinfish.demo.zh=test-en-image:E1",
    "qilinfish.demo.en=test-en-image:E1",
    "qilinfish.legal.name=（測試用名稱）",
    "qilinfish.legal.updated=2026-12-09"
})
class LegalPagesTest {

    static final String NAME = "（測試用名稱）";

    /** Seller handbook, "We require that our software sellers": the sentence Paddle asks for in the terms, word for word. */
    static final String RESELLER = "Our order process is conducted by our online reseller Paddle.com. "
        + "Paddle.com is the Merchant of Record for all our orders. "
        + "Paddle provides all customer service inquiries and handles returns";

    /** Section heading ids, one per spec item, the same in both languages. */
    static final Map<String, List<String>> SECTIONS = Map.of(
        "/refund", List.of("refund-window", "refund-after-14-days", "refund-how", "refund-paddle",
            "refund-cancels", "refund-cancel-vs-refund", "refund-rights", "refund-updated"),
        "/terms", List.of("terms-provider", "terms-paddle", "terms-license", "terms-subscription", "terms-refund",
            "terms-ai-keys", "terms-ai-output", "terms-prohibited", "terms-warranty", "terms-changes", "terms-law",
            "terms-contact"),
        "/privacy", List.of("privacy-who", "privacy-collect", "privacy-not-collect", "privacy-purposes",
            "privacy-recipients", "privacy-direct", "privacy-transfer", "privacy-retention", "privacy-rights",
            "privacy-cookies-changes"));

    /** Spec 19, 20 and F5: sentences and items the pages must not have; the last two are buyer-facing words the tickets forbid. */
    static final List<String> FORBIDDEN = List.of(
        "all sales are final", "no refunds", "non-refundable", "一律不退", "所有銷售皆為最終", "售出不退",
        "without notice", "at any time without", "隨時變更", "不另通知", "另行通知",
        "最終解釋權", "解釋權", "sole discretion", "exclusive right to interpret",
        "一概不負責", "不負任何責任", "no liability", "any liability whatsoever",
        "only in the courts", "exclusively in", "只能在台灣", "專屬管轄",
        "waive", "拋棄", "放棄",
        "+886", "Tel:", "電話：", "地址：", "Address:",
        "representative", "代表人", "兒童", "children",
        "金鑰", "使用憑證");

    static final Pattern FOOTER = Pattern.compile("<footer class=\"qf-footer\">.*?</footer>", Pattern.DOTALL);

    @Autowired
    TestRestTemplate http;

    @Test
    void allSixPagesAnswerWithTheNameAndTheDate() {
        for (String page : SECTIONS.keySet()) {
            for (String path : new String[] { page, "/en" + page }) {
                String body = ok(path);
                assertThat(body).as(path).contains(NAME, "2026-12-09", "qilinfish@qilinfish.com");
            }
        }
        assertThat(ok("/terms")).contains(NAME + "（以麒麟魚 Qilinfish Studio 的名義經營）");
        assertThat(ok("/en/terms")).contains(NAME + ", operating as Qilinfish Studio");
        assertThat(ok("/privacy")).contains(NAME + "（以麒麟魚 Qilinfish Studio 的名義經營）");
        assertThat(ok("/en/privacy")).contains(NAME + ", operating as Qilinfish Studio");
    }

    @Test
    void everySectionTheSpecListsIsThereInBothLanguages() {
        SECTIONS.forEach((page, ids) -> {
            for (String path : new String[] { page, "/en" + page }) {
                String body = ok(path);
                List<String> found = Pattern.compile("<h2 id=\"([a-z0-9-]+)\"").matcher(body).results()
                    .map(m -> m.group(1)).toList();
                assertThat(found).as(path + " sections, in order").containsExactlyElementsOf(ids);
            }
        });
    }

    @Test
    void theTermsCarryPaddlesResellerSentenceWordForWord() {
        assertThat(ok("/terms")).contains(RESELLER, "Merchant of Record", "我們所有訂單的賣方");
        assertThat(ok("/en/terms")).contains(RESELLER);
    }

    @Test
    void noPageHasASentenceTheSpecSaysNotToWrite() {
        for (String page : SECTIONS.keySet()) {
            for (String path : new String[] { page, "/en" + page }) {
                String text = ok(path).toLowerCase();
                for (String bad : FORBIDDEN) {
                    assertThat(text).as(path + " must not contain: " + bad).doesNotContain(bad.toLowerCase());
                }
            }
        }
    }

    @Test
    void theRetentionWordingFollowsTheSpec() {
        assertThat(ok("/privacy")).contains("訂閱期間保存", "為了處理退款和爭議", "直到你要求刪除為止", "30 天內處理");
        assertThat(ok("/en/privacy")).contains("kept while the subscription lasts", "to handle refunds and disputes",
            "until you ask us to delete it", "within 30 days");
    }

    @Test
    void everyPageLinksToTheThreePagesInItsOwnLanguage() {
        String[] pages = { "/about", "/products", "/products/content", "/blog", "/cases", "/contact", "/resources",
            "/survey/verify", "/survey/content", "/terms", "/privacy", "/refund" };
        for (String page : pages) {
            assertThat(footer(page)).as(page).contains(
                "<a href=\"/terms\">服務條款</a>", "<a href=\"/privacy\">隱私權政策</a>", "<a href=\"/refund\">退款政策</a>");
            assertThat(footer("/en" + page)).as("/en" + page).contains(
                "<a href=\"/en/terms\">Terms of Service</a>", "<a href=\"/en/privacy\">Privacy Policy</a>",
                "<a href=\"/en/refund\">Refund Policy</a>");
        }
        // an article exists in one language only, so each language is checked with its own fixture
        assertThat(footer("/blog/test-zh-solo")).contains("<a href=\"/terms\">服務條款</a>");
        assertThat(footer("/en/blog/test-en-image")).contains("<a href=\"/en/terms\">Terms of Service</a>");
    }

    String ok(String __path) {
        ResponseEntity<String> r = http.getForEntity(__path, String.class);
        assertThat(r.getStatusCode()).as(__path).isEqualTo(HttpStatus.OK);
        return r.getBody();
    }

    String footer(String __path) {
        Matcher m = FOOTER.matcher(ok(__path));
        assertThat(m.find()).as(__path + " has a footer").isTrue();
        return m.group();
    }
}
