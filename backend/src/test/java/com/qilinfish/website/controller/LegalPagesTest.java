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
    void theTermsSayTheBuyerProvidesTheAiAndPaysForIt() {
        String zh = ok("/terms");
        assertThat(zh).contains(
            "6. AI 由你自己準備，費用和我們無關",
            "Trunifact 不提供、不轉售、也不代購任何 AI 服務。訂閱費用只是 Trunifact 這個軟體的費用。",
            "Trunifact 需要的 AI 由你自己準備。你可以用雲端的 AI 服務，也可以用你自己架設的模型。",
            "用你自己設定的相容服務時，上網搜尋和讀取網頁還需要你自己的 Parallel 帳號和 API key。",
            "Parallel 這一類你為了使用 Trunifact 而連接的第三方服務，是相關衍生服務，也由你自己準備。",
            "這一段對「AI 服務」和「AI 的費用」的規定，同樣適用於相關衍生服務和它們的費用。",
            "不論用哪一種，AI 的全部費用都由你自己負擔。",
            "雲端服務的使用費由你直接付給那個服務；自己架設時，硬體、電費和其他成本由你自己承擔。",
            "這些費用不經過我們，我們不收取、不代收、也不抽成，和我們沒有關係。",
            "你和 AI 服務之間的關係，適用那個服務自己的條款和隱私權政策，不適用這份條款。",
            "AI 服務的價格、額度、中斷、變更或停止，我們不能控制，也不負責。",
            "<a href=\"/refund\">退款政策</a>退的是訂閱費用。",
            "你付給 AI 服務的費用，我們不能退還，請依那個服務自己的規則處理。",
            "你的 API key 存在你的電腦上，Trunifact 只把它送給對應的 AI 服務，不會送給我們。",
            "以 Paddle 結帳畫面顯示的為準。這個價格只是 Trunifact 軟體的費用，不含 AI 的費用（見第 6 段）。</li>")
            .doesNotContain("你自己的 AI 服務 API key 和費用");
        String en = ok("/en/terms");
        assertThat(en).contains(
            "6. You provide the AI; its costs have no connection with us",
            "Trunifact does not provide or resell any AI service, and does not buy one for you. The subscription fee pays for the Trunifact software only.",
            "You provide the AI that Trunifact needs. You can use a cloud AI service or a model that you run yourself.",
            "If you use a compatible service you set up yourself, web search and page reading also need your own Parallel account and API key.",
            "Third-party services like Parallel that you connect to Trunifact are related services, and you provide them too.",
            "What this section says about an \"AI service\" and \"AI costs\" applies in the same way to related services and their costs.",
            "In both cases, you pay all the AI costs. You pay a cloud service's usage charges directly to that service.",
            "If you run a model yourself, you pay for the hardware, the electricity and any other costs.",
            "These costs do not pass through us. We do not charge them, collect them or take a share of them, and they have no connection with us.",
            "Your relationship with an AI service is covered by that service's own terms and privacy policy, not by these terms.",
            "We do not control an AI service's prices, quotas, outages, changes or shutdown, and we are not responsible for them.",
            "The <a href=\"/en/refund\">Refund Policy</a> refunds your subscription fee.",
            "We cannot refund what you paid to an AI service. For those charges, follow that service's own rules.",
            "Your API keys are stored on your computer. Trunifact sends each key only to its AI service, never to us.",
            "is the amount shown at Paddle's checkout. This price pays for the Trunifact software only. It does not include AI costs (see section 6).</li>")
            .doesNotContain("Your own AI service API keys and costs");
    }

    @Test
    void theRefundPolicySaysAiCostsAreNotRefunded() {
        Map<String, String[]> pages = Map.of(
            "/refund", new String[] { "/terms#terms-ai-keys",
                "退款退的是你付給 Trunifact 的訂閱費用。你付給 AI 服務的費用不在退款範圍內，我們不能退還，請依那個服務自己的規則處理（見",
                "服務條款第 6 段</a>）。" },
            "/en/refund", new String[] { "/en/terms#terms-ai-keys",
                "A refund gives back the subscription fee you paid for Trunifact. What you paid to an AI service is not part of the refund. "
                    + "We cannot refund it; for those charges, follow that service's own rules (see ",
                "section 6 of the Terms of Service</a>)." });
        pages.forEach((path, expected) -> {
            String body = ok(path);
            int start = body.indexOf("<h2 id=\"refund-paddle\"");
            int end = body.indexOf("<h2 id=\"refund-cancels\"");
            assertThat(start).as(path + " has section 4").isGreaterThan(-1);
            assertThat(end).as(path + " has section 5 after section 4").isGreaterThan(start);
            String section4 = body.substring(start, end);
            assertThat(section4).as(path + " section 4").contains(expected[1], expected[2],
                "<a href=\"" + expected[0] + "\">");
            String added = section4.substring(section4.indexOf(expected[1]));
            for (String bad : FORBIDDEN) {
                assertThat(added.toLowerCase()).as(path + " new paragraph must not contain: " + bad)
                    .doesNotContain(bad.toLowerCase());
            }
        });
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
