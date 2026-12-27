package com.qilinfish.website.controller;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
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
@AutoConfigureTestRestTemplate
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "qilinfish.articles.dir=src/test/resources/articles",
    "qilinfish.mail.enabled=false",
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
            "privacy-recipients", "privacy-direct", "privacy-transfer", "privacy-retention", "privacy-security",
            "privacy-rights", "privacy-cookies-changes"));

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
        // W9: section 1 paragraph 2 says what the two-zone product does
        assertThat(ok("/terms")).contains("<p>Trunifact 是在 Windows 電腦上執行的桌面程式，搭配你自己選的 AI 服務，"
            + "協助你對於你想了解的事物蒐集或整理內外部資訊，在你的參與下持續精煉與幫助你吸收。</p>").doesNotContain("研究、撰寫和查核\u6587\u7AE0");
        assertThat(ok("/en/terms")).contains("<p>Trunifact is a desktop program for Windows computers. Together with an AI service "
            + "that you choose, it helps you gather or organize internal and external information about the things you want to "
            + "understand, and, with your participation, keeps refining it and helps you absorb it.</p>").doesNotContain("research, write and check articles");
    }

    /** W9: the terms and the privacy policy say "learning records"; nothing is left of the zone, the export and the image generation that were removed. */
    @Test
    void theLegalPagesDescribeTheTwoZoneProduct() {
        assertThat(ok("/privacy")).contains("<li>你的學習紀錄、提示、上傳的檔案、研究和查核的紀錄。這些都存在你的電腦上，不會送給我們。</li>");
        assertThat(ok("/en/privacy")).contains("<li>Your learning records, prompts, uploaded files, research and checking records. They stay on your computer and are not sent to us.</li>");
        for (String page : SECTIONS.keySet()) {
            for (String path : new String[] { page, "/en" + page }) {
                assertThat(ok(path).toLowerCase()).as(path).doesNotContain("腦力激盪", "brainstorm", "彙整資訊", "compiled information",
                    "匯出", "export", "brief", "ai 產生的圖片", "images the ai generates");
            }
        }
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

    /** trunifact-only B7: the surveys are no longer collected; the old answers stay described. B8: no link to a retired page. */
    @Test
    void thePrivacyPolicySaysTheSurveysAreNoLongerCollected() {
        assertThat(ok("/privacy")).contains(
            "<li>問卷（已停止收集）：你以前填的姓名、公司、聯絡方式（email 或電話）和你的答案，以及頁面的語言。</li>",
            "沒有 email 我們就不能完成訂閱和寄出授權碼。聯絡表單是自願填寫的，以前的問卷也是。我們不用自動化的方式",
            "<li>問卷答案：在改進產品需要時保存，不再需要或你撤回同意時刪除。</li>")
            .doesNotContain("<li>問卷：你填的姓名", "聯絡表單和問卷都是自願填寫的。");
        assertThat(ok("/en/privacy")).contains(
            "<li>Surveys (no longer collected): the name, company, contact details (email or phone) and answers you entered in the past, and the page language.</li>",
            "Without an email address we cannot complete a subscription or send you a license code. The contact form is optional, and so were the surveys. We do not make decisions",
            "<li>Survey answers: kept as long as we need them to improve the product, and deleted when we no longer need them or when you withdraw your consent.</li>")
            .doesNotContain("<li>Surveys: the name", "The contact form and the surveys are optional.");
        for (String page : SECTIONS.keySet()) {
            for (String path : new String[] { page, "/en" + page }) {
                assertThat(ok(path)).as(path).doesNotContain("/survey", "/products/verify");
            }
        }
    }

    /** site-security B6: one sentence replaced word for word, the rest of the item unchanged; the date is the acceptance day. */
    @Test
    void thePrivacyPolicySaysTheContactFormKeepsTheIpInMemoryForAnHour() throws Exception {
        assertThat(ok("/privacy")).contains(
            "<li>網站沒有分析工具和廣告追蹤。我們自己的程式（網站和訂閱伺服器）不會把你的 IP 位址和瀏覽器資訊寫進檔案或資料庫。"
            + "你送出聯絡表單時，網站會在記憶體暫存你的 IP 位址和送出時間，最多一小時，只用來限制送出次數、防止濫用。"
            + "你在訂閱頁填 email 並按下一步時，訂閱伺服器也會為了同樣的目的，在記憶體暫存你的 IP 位址和時間，最多兩分鐘。"
            + "替我們傳送網路流量的服務會處理你的 IP 位址，見第 5 段。</li>")
            .doesNotContain("不記錄你的 IP 位址和瀏覽器資訊");
        assertThat(ok("/en/privacy")).contains(
            "<li>The website has no analytics and no advertising trackers. Our own programs (the website and the subscription server) "
            + "do not write your IP address or browser details to a file or database. When you send the contact form, the website keeps "
            + "your IP address and the time of sending in memory for up to one hour, only to limit how often the form can be sent and to "
            + "prevent abuse. When you enter your email on the subscription page and go to the next step, the subscription server also "
            + "keeps your IP address and the time in memory for up to two minutes, for the same purpose. The services that carry network traffic for us do process your IP address; see section 5.</li>")
            .doesNotContain("do not record your IP address or browser details");
        String yml = new String(getClass().getResourceAsStream("/application.yml").readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        assertThat(yml).containsPattern("\\n    updated: 2026-12-24\\s");
    }

    /** license-server security S5: an unpaid email is not stored; the old sentence about keeping the checkout record is gone. */
    @Test
    void thePrivacyPolicySaysAnUnpaidEmailIsNotStored() {
        assertThat(ok("/privacy")).contains(
            "<li>你的 email。你在訂閱頁填寫，或由 Paddle 提供。你填了 email 但沒有完成付款時，我們不保存這個 email。</li>")
            .doesNotContain("我們也會留下這筆結帳紀錄");
        assertThat(ok("/en/privacy")).contains(
            "<li>Your email address. You enter it on the subscription page, or Paddle gives it to us. "
            + "If you enter your email but do not finish paying, we do not store that email.</li>")
            .doesNotContain("we still keep that checkout record");
    }

    /** policy-peer-review behaviour 12 (P10): five retention items by kind of data, the old ones gone, the last three unchanged. */
    @Test
    void theRetentionWordingFollowsTheSpec() {
        assertThat(ok("/privacy")).contains(
            "<li>訂閱紀錄（包括 Paddle 的通知，以及我們寄給你的授權碼信和驗證碼信）：訂閱期間保存。訂閱結束後，在處理退款和爭議需要時繼續保存，不再需要時刪除。</li>",
            "<li>伺服器紀錄檔：在找出錯誤和防止濫用需要時保存，不再需要時刪除。</li>",
            "<li>聯絡表單和來信：在處理你的詢問需要時保存，不再需要時刪除。</li>",
            "<li>問卷答案：在改進產品需要時保存，不再需要或你撤回同意時刪除。</li>",
            "<li>你可以隨時寫信要求刪除，我們會在 30 天內處理。</li>",
            "<li>訂閱還有效時刪除它的資料，Trunifact 就不能再確認訂閱，會停止運作。</li>",
            "<li>訂閱紀錄和處理訂閱的紀錄檔每天會做一份加密的備份；資料刪除後，舊的備份裡可能還有副本。</li>",
            "<li>Paddle 保存的交易資料，依 Paddle 自己的政策和法律規定保存。</li>")
            .doesNotContain("沒有完成付款的結帳紀錄", "為了處理退款和爭議", "直到你要求刪除為止", "保存到你要求刪除為止", "你寫信要求刪除，我們會在 30 天內處理。");
        assertThat(ok("/en/privacy")).contains(
            "<li>Subscription records (including Paddle's notifications and the license code and verification code emails we send you): kept while the subscription lasts. After it ends, kept as long as we need them to handle refunds and disputes, and deleted when we no longer need them.</li>",
            "<li>Server logs: kept as long as we need them to find errors and prevent abuse, and deleted when we no longer need them.</li>",
            "<li>Contact form messages and emails you send us: kept as long as we need them to handle your question, and deleted when we no longer need them.</li>",
            "<li>Survey answers: kept as long as we need them to improve the product, and deleted when we no longer need them or when you withdraw your consent.</li>",
            "<li>You can ask us by email to delete your data at any time. We handle your request within 30 days.</li>",
            "<li>If you ask us to delete the data of a subscription that is still active, Trunifact can no longer confirm it and stops working.</li>",
            "<li>We make an encrypted backup of the subscription records and the subscription-handling logs every day; after your data is deleted, older backups can still contain a copy.</li>",
            "<li>Paddle keeps transaction data under its own policy and the law.</li>")
            .doesNotContain("Unfinished checkout records", "Subscription data: kept while", "until you ask us to delete", "kept to handle refunds and disputes",
                "When you ask us by email to delete your data, we do it within 30 days.");
    }

    /** policy-peer-review behaviours 11, 13 and 14 (PP2): sections 6 and 9 word for word, the old sentence gone, the renumbering. */
    @Test
    void thePrivacyPolicyHasTheReviewedSections() {
        String zh = ok("/privacy");
        assertThat(zh).contains(
            "<p>cookie 和瀏覽器儲存，寫在第 11 段。</p>",
            "Trunifact 用你自己的 API key，把你寫的想法、提示、你上傳的檔案的文字，以及研究和查核時讀到的網頁內容送給它們。請不要上傳你不想交給這些服務的資料。",
            "<li>查核時，Trunifact 會直接打開研究找到的來源網頁；來源打不開時，會到 web.archive.org 查存檔。這些網站會看到你的 IP 位址。</li>",
            "<h2 id=\"privacy-security\">9. 我們怎麼保護你的資料</h2>",
            "<li>你的電腦和我們的網站、訂閱伺服器之間的連線是加密的。</li>",
            "<li>只有負責維護的人可以存取伺服器上的資料。</li>",
            "<li>沒有任何傳輸或儲存方式是絕對安全的，所以我們不能保證資料絕對不會外洩。</li>",
            "<li>如果發生個人資料外洩，我們會在查明後盡快用 email 通知受影響的人，並依法通報主管機關。</li>",
            "<h2 id=\"privacy-rights\">10. 你的權利和怎麼行使</h2>",
            "<h2 id=\"privacy-cookies-changes\">11. cookie、政策的變更和生效日期</h2>")
            .doesNotContain("寫在第 10 段", "把你的 brief、提示和\u6587\u7AE0內容送給它們。", "\u6587\u7AE0引用的來源網頁", "你的\u6587\u7AE0、brief", "<li>訂閱紀錄的每日備份是加密的。</li>");
        assertThat(securityItems(zh)).isEqualTo(4);
        String en = ok("/en/privacy");
        assertThat(en).contains(
            "<p>Cookies and browser storage are described in section 11.</p>",
            "Trunifact uses your own API key and sends them the ideas you write, your prompts, the text of the files you upload, and the web page content read during research and checking. Please do not upload material that you do not want to give to these services.",
            "<li>When fact-checking, Trunifact opens the source pages found in research directly; if a source does not open, it looks for a copy on web.archive.org. These sites see your IP address.</li>",
            "<h2 id=\"privacy-security\">9. How we protect your data</h2>",
            "<li>The connections between your computer and our website and subscription server are encrypted.</li>",
            "<li>Only the people who maintain the servers can access the data on them.</li>",
            "<li>No method of transmission or storage is completely secure, so we cannot guarantee that data will never leak.</li>",
            "<li>If a personal data breach happens, we tell the people affected by email as soon as possible after we have established the facts, and we report it to the authorities as the law requires.</li>",
            "<h2 id=\"privacy-rights\">10. Your rights and how to use them</h2>",
            "<h2 id=\"privacy-cookies-changes\">11. Cookies, changes to this policy, and effective date</h2>")
            .doesNotContain("described in section 10.", "sends them your briefs, prompts and article content.", "When checking an article", "Your articles, briefs",
                "<li>The daily backups of the subscription records are encrypted.</li>");
        assertThat(securityItems(en)).isEqualTo(4);
    }

    /** license-security-low B5 (D9): number of items in section 9 (privacy-security). */
    private static int securityItems(String page) {
        int start = page.indexOf("<h2 id=\"privacy-security\">");
        int end = page.indexOf("<h2 id=\"privacy-rights\">", start);
        String section = page.substring(start, end);
        return section.split("<li>", -1).length - 1;
    }

    /** license-security-low B5 (D6): section 2 says an email with no subscription is only kept in memory for up to one hour. */
    @Test
    void thePrivacyPolicySaysAnEmailWithNoSubscriptionIsOnlyKeptInMemory() {
        assertThat(ok("/privacy")).contains(
            "<li>用 email 啟用時，你的 email 和我們寄給你的驗證碼。這個 email 沒有訂閱時，我們不保存它，只在記憶體暫存最多一小時，用來限制索取驗證碼的次數。</li>");
        assertThat(ok("/en/privacy")).contains(
            "<li>If you activate with email: your email address and the verification code we send you. "
            + "If that email has no subscription, we do not store it. We only keep it in memory for up to one hour, "
            + "to limit how often a code can be requested.</li>");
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
        String[] pages = { "/about", "/products/content", "/blog", "/cases", "/contact", "/resources",
            "/terms", "/privacy", "/refund" };
        for (String page : pages) {
            assertThat(footer(page)).as(page).contains(
                "<a href=\"/terms\">服務條款</a>", "<a href=\"/privacy\">隱私權政策</a>", "<a href=\"/refund\">退款政策</a>");
            assertThat(footer("/en" + page)).as("/en" + page).contains(
                "<a href=\"/en/terms\">Terms of Service</a>", "<a href=\"/en/privacy\">Privacy Policy</a>",
                "<a href=\"/en/refund\">Refund Policy</a>");
            // trunifact-only B9: the contact link, to the right of the three
            assertThat(footer(page)).as(page).containsSubsequence("<a href=\"/refund\">退款政策</a>",
                "<span class=\"qf-footer__legal\"><a href=\"/contact\">聯絡我們</a></span>");
            assertThat(footer("/en" + page)).as("/en" + page).containsSubsequence("<a href=\"/en/refund\">Refund Policy</a>",
                "<span class=\"qf-footer__legal\"><a href=\"/en/contact\">Contact us</a></span>");
        }
        // interface-polish behaviour 39: three parts, and no made-up build number
        assertThat(footer("/about").split("<span", -1)).hasSize(4);
        assertThat(footer("/about")).doesNotContain("cloudflare", "build");
        // an article exists in one language only, so each language is checked with its own fixture
        assertThat(footer("/blog/test-zh-solo")).contains("<a href=\"/terms\">服務條款</a>");
        assertThat(footer("/en/blog/test-en-image")).contains("<a href=\"/en/terms\">Terms of Service</a>");
    }

    /** policy-peer-review behaviours 1–2 (P2, P8): section 4 gets the Early Access item after the price and the end-of-subscription item last. */
    @Test
    void termsSection4ExplainsEarlyAccessAndWhatHappensAfterTheSubscriptionEnds() {
        List<String> zh = items(section(ok("/terms"), "terms-subscription", "terms-refund"));
        assertThat(zh).as("/terms section 4 items").hasSize(7);
        assertThat(zh.get(0)).startsWith("Early Access 方案每月 US$5");
        assertThat(zh.get(1)).isEqualTo(
            "Early Access 表示 Trunifact 還在持續開發，功能可能增加、調整或移除。這不影響你取消訂閱和申請退款的權利。");
        assertThat(zh.get(2)).isEqualTo("訂閱每個月自動續訂，自動扣款，直到你取消。");
        assertThat(zh.get(6)).isEqualTo(
            "訂閱結束後，Trunifact 最晚在一天後停止運作，之後就不能再使用，包括查看學習紀錄。你的學習紀錄和檔案仍然留在你的電腦上，我們不會刪除。"
                + "重新訂閱後，你可以繼續使用原來的內容。");
        List<String> en = items(section(ok("/en/terms"), "terms-subscription", "terms-refund"));
        assertThat(en).as("/en/terms section 4 items").hasSize(7);
        assertThat(en.get(0)).startsWith("The Early Access plan costs US$5 per month");
        assertThat(en.get(1)).isEqualTo("Early Access means that Trunifact is still being developed, and features may be added, "
            + "changed or removed. This does not affect your right to cancel your subscription or ask for a refund.");
        assertThat(en.get(2)).isEqualTo("The subscription renews and is charged automatically every month until you cancel.");
        assertThat(en.get(6)).isEqualTo("After your subscription ends, Trunifact stops working within one day. You can then no longer use it, and this includes viewing "
            + "learning records. Your learning records and files stay on your computer, and we do not delete them. If you subscribe again, you can continue with the same content.");
    }

    /** policy-peer-review behaviour 3 (P4, P5): section 7 is these seven items in this order. */
    @Test
    void termsSection7HasTheSevenItemsOfTheSpec() {
        assertThat(items(section(ok("/terms"), "terms-ai-output", "terms-prohibited"))).containsExactly(
            "你用 Trunifact 產出的學習紀錄和其他內容，在你和我們之間歸你所有。我們不主張這些內容的權利。",
            "我們只提供框架，不提供任何形式的答案。你必須對產出負責任。",
            "AI 產出的內容可能有錯誤、遺漏或過時的資訊。Trunifact 的查核能幫你找出一部分問題，但不能保證找出全部。",
            "AI 產出的內容不是法律、醫療、財務或其他專業建議。需要專業判斷時，請找合格的專業人員。"
                + "AI 也可能為別人產出相似的內容，所以我們不保證你的內容獨一無二。",
            "發表或使用之前，請自己檢查內容。",
            "你放進 Trunifact 的資料（例如上傳的檔案），你要有權利使用。",
            "你的學習紀錄和檔案存在你的電腦上。我們沒有副本，也不能幫你救回。請自己備份重要的內容。");
        assertThat(ok("/terms")).doesNotContain("你要為你發表和使用的內容負責");
        assertThat(items(section(ok("/en/terms"), "terms-ai-output", "terms-prohibited"))).containsExactly(
            "As between you and us, the learning records and other content you produce with Trunifact are yours. We claim no rights in them.",
            "We provide only a framework. We do not provide answers of any kind. You must take responsibility for the output.",
            "AI output can contain mistakes, gaps or out-of-date information. Trunifact's checks can help you find some of these "
                + "problems, but they cannot promise to find all of them.",
            "AI output is not legal, medical, financial or other professional advice. When you need professional judgment, ask a "
                + "qualified professional. AI can also produce similar content for other people, so we do not promise that your "
                + "content is unique.",
            "Check the content yourself before you publish or use it.",
            "You must have the right to use the material you put into Trunifact, such as files you upload.",
            "Your learning records and files are stored on your computer. We have no copy and cannot recover them for you. "
                + "Please back up important content yourself.");
        assertThat(ok("/en/terms")).doesNotContain("You are responsible for what you publish and use");
    }

    /**
     * policy-peer-review behaviours 4–5 (P1, P6): four new prohibited uses before the last one, and the notice-and-refund paragraph last.
     * terms-academic-claims behaviours 1–2 (T2, T3, T5, F5): academic dishonesty with its three sub-items, then false statements
     * about Trunifact, both before the last one; the paragraphs are unchanged.
     */
    @Test
    void termsSection8AddsFourUsesAndTheRefundWhenWeStop() {
        String zh = section(ok("/terms"), "terms-prohibited", "terms-warranty");
        assertThat(listMarkup(zh)).isEqualTo(list(
            "做違反法律的事；",
            "詐騙、發送垃圾訊息，或冒充別人；",
            "侵害別人的著作權、商標或其他權利；",
            "產生騷擾、仇恨、未經當事人同意的性內容，或其他傷害別人的內容；",
            "繞過或干擾訂閱的確認和啟用，或攻擊、探測我們的訂閱伺服器和網站；",
            "對 Trunifact 做反向工程、反編譯或試圖取得原始碼，但法律允許的情況除外；",
            "製作或散布惡意程式；",
            "未經本人同意，用 AI 產生或使用他人的肖像或聲音，包括深偽內容；",
            "故意製作或散布假訊息；",
            "把 Trunifact 或它的產出用在學術不誠實的事，包括："
                + list("經營論文代寫、代筆服務，讓別人把成品當成自己的作品，交去評分或審查；",
                    "替別人完成作業、論文、考試或認證的作答；",
                    "把產出當成你自己獨立完成的作品，交給學校、考試或認證機構，而對方的規則不允許；"),
            "對 Trunifact 做不實或誤導的陳述，包括但不限於宣稱或暗示使用 Trunifact 或它的產出就能保證通過考試，或取得認證、學位或成績；",
            "轉售或分享你的訂閱。"));
        assertThat(paragraphs(zh)).containsExactly(
            "使用 Trunifact 時，你不可以：",
            "你嚴重違反這一段時，我們可以暫停或終止你的訂閱，並用 email 告訴你原因。",
            "如果我們停止提供 Trunifact，或不是因為你違反條款而終止你的訂閱，我們會事先用 email 通知你，並退還這一期還沒使用的部分。");
        String en = section(ok("/en/terms"), "terms-prohibited", "terms-warranty");
        assertThat(listMarkup(en)).isEqualTo(list(
            "break the law;",
            "commit fraud, send spam, or pretend to be someone else;",
            "infringe anyone's copyright, trademark or other rights;",
            "produce harassment, hate, sexual content made without the consent of the people shown, or other content that harms people;",
            "get around or interfere with subscription checks and activation, or attack or probe our subscription server or website;",
            "reverse engineer or decompile Trunifact or try to get its source code, except where the law allows it;",
            "make or spread malware;",
            "use AI to generate or use another person's likeness or voice without that person's consent, including deepfakes;",
            "deliberately make or spread disinformation;",
            "use Trunifact or its output for academic dishonesty, including:"
                + list("running an essay mill, paper mill or ghostwriting service whose customers submit the delivered work as their own "
                        + "for grading or review;",
                    "completing assignments, papers, exams or certification assessments for another person;",
                    "submitting output as work you did on your own to a school, an exam body or a certification body whose rules do not "
                        + "allow it;"),
            "make false or misleading statements about Trunifact, including but not limited to claiming or suggesting that using "
                + "Trunifact or its output guarantees passing an exam, or getting a certification, a degree or a grade;",
            "resell or share your subscription."));
        assertThat(paragraphs(en)).containsExactly(
            "When you use Trunifact, you may not:",
            "If you seriously break this section, we may suspend or end your subscription, and we will tell you the reason by email.",
            "If we stop providing Trunifact, or end your subscription for a reason other than you breaking these terms, we will tell "
                + "you by email in advance and refund the unused part of the current billing period.");
    }

    /** terms-academic-claims behaviour 3 (T4): no promise of an exam pass or a certification, between the AI-output item and the liability limit. */
    @Test
    void termsSection9DoesNotPromiseAnExamPassOrACertification() {
        assertThat(items(section(ok("/terms"), "terms-warranty", "terms-changes"))).containsExactly(
            "我們會盡力讓 Trunifact 和訂閱伺服器正常運作，但不保證它們永遠不中斷、沒有錯誤。"
                + "訂閱伺服器、網路或你的 AI 服務出問題時，Trunifact 可能暫時不能使用。",
            "我們不保證 AI 產出的內容正確或完整（見第 7 段）。",
            "我們不保證你使用 Trunifact 或它的產出，就能通過考試，取得認證、學位或成績，或得到任何特定的結果。",
            "在法律允許的範圍內，我們對你的賠償責任總額，以你在事情發生前 12 個月內為 Trunifact 付的訂閱費用為上限。",
            "上面的限制不適用於法律規定不能限制的責任，例如我們故意或重大過失造成的損害，或造成人身傷亡的責任。",
            "這一段不影響你依所在地的消費者保護法律享有的權利。");
        assertThat(items(section(ok("/en/terms"), "terms-warranty", "terms-changes"))).containsExactly(
            "We work to keep Trunifact and the subscription server running, but we do not promise that they will never be interrupted "
                + "or never have errors. If the subscription server, the internet or your AI service has a problem, Trunifact may be "
                + "unavailable for a while.",
            "We do not promise that AI output is correct or complete (see section 7).",
            "We do not promise that using Trunifact or its output will make you pass an exam, get a certification, a degree or a grade, "
                + "or get any specific result.",
            "To the extent the law allows, our total liability to you is limited to the subscription fees you paid for Trunifact in the "
                + "12 months before the event that caused the claim.",
            "These limits do not apply to liability that the law does not allow us to limit, such as damage we cause on purpose or "
                + "through gross negligence, or death or personal injury.",
            "This section does not affect the rights you have under the consumer protection law where you live.");
    }

    /** policy-peer-review behaviour 6 (P3): price changes move out of item 1 into their own item after item 2. */
    @Test
    void termsSection10GivesPriceChanges30DaysNotice() {
        assertThat(items(section(ok("/terms"), "terms-changes", "terms-law"))).containsExactly(
            "我們要修改這份條款或退款政策時，會在生效之前用 email 通知訂閱中的買家，並在這裡更新日期。",
            "你不同意時，可以在變更生效之前取消訂閱，之後就不會再扣款。",
            "訂閱價格變更時，我們會在生效前至少 30 天用 email 通知你。新價格從生效後的下一次續訂開始適用。"
                + "你不同意時，可以在那之前取消訂閱，之後就不會再扣款。",
            "只改錯字或排版、不影響你權利的修改，我們只更新這裡的日期。");
        assertThat(items(section(ok("/en/terms"), "terms-changes", "terms-law"))).containsExactly(
            "Before a change to these terms or the Refund Policy takes effect, we tell current subscribers by email and update the date on this page.",
            "If you do not agree, you can cancel before the change takes effect, and you will not be charged again.",
            "If the subscription price changes, we tell you by email at least 30 days before the change takes effect. The new price "
                + "applies from your next renewal after that. If you do not agree, you can cancel before then, and you will not be charged again.",
            "For changes that only fix typos or layout and do not affect your rights, we only update the date on this page.");
    }

    /** policy-peer-review behaviour 7 (P9): the Chinese version applies, as the last paragraph of section 12. */
    @Test
    void termsSection12SaysTheChineseVersionApplies() {
        List<String> zh = paragraphs(section(ok("/terms"), "terms-contact", "</article>"));
        assertThat(zh).hasSize(3);
        assertThat(zh.get(2)).isEqualTo("服務條款、退款政策和隱私權政策的中文版和英文版不一致時，以中文版為準。");
        List<String> en = paragraphs(section(ok("/en/terms"), "terms-contact", "</article>"));
        assertThat(en).hasSize(3);
        assertThat(en.get(2)).isEqualTo(
            "If the Chinese and English versions of the Terms of Service, the Refund Policy or the Privacy Policy differ, the Chinese version applies.");
    }

    /** policy-peer-review behaviour 9 (P15, F1): the same stop-or-end rule as the last exception in refund section 2. */
    @Test
    void refundSection2AddsTheRefundWhenWeStop() {
        List<String> zh = items(section(ok("/refund"), "refund-after-14-days", "refund-how"));
        assertThat(zh).hasSize(3);
        assertThat(zh.get(0)).isEqualTo("你所在地的法律給你更多的退款權利。這時依法律處理。");
        assertThat(zh.get(2)).isEqualTo(
            "我們停止提供 Trunifact，或不是因為你違反條款而終止你的訂閱。這時我們會事先用 email 通知你，並退還這一期還沒使用的部分。");
        List<String> en = items(section(ok("/en/refund"), "refund-after-14-days", "refund-how"));
        assertThat(en).hasSize(3);
        assertThat(en.get(0)).isEqualTo("The law where you live gives you a wider right to a refund. Then the law applies.");
        assertThat(en.get(2)).isEqualTo("We stop providing Trunifact, or end your subscription for a reason other than you breaking "
            + "the terms. Then we tell you by email in advance and refund the unused part of the current billing period.");
    }

    /** The part of a rendered page from {@code <h2 id="from">} up to {@code <h2 id="to">}, or up to {@code to} itself when it is a closing tag. */
    String section(String body, String from, String to) {
        int start = body.indexOf("<h2 id=\"" + from + "\"");
        int end = body.indexOf(to.startsWith("</") ? to : "<h2 id=\"" + to + "\"", Math.max(start, 0));
        assertThat(start).as("section " + from).isGreaterThan(-1);
        assertThat(end).as("end of section " + from).isGreaterThan(start);
        return body.substring(start, end);
    }

    static List<String> items(String html) {
        return Pattern.compile("<li>(.*?)</li>", Pattern.DOTALL).matcher(html).results().map(m -> m.group(1).strip()).toList();
    }

    /** From the first {@code <ul>} to the last {@code </ul>}, without the whitespace around list tags; unlike items() it keeps nesting. */
    static String listMarkup(String html) {
        int start = html.indexOf("<ul>");
        int end = html.lastIndexOf("</ul>");
        assertThat(start).as("the section has a list").isGreaterThan(-1);
        assertThat(end).as("the list is closed").isGreaterThan(start);
        return html.substring(start, end + "</ul>".length()).replaceAll("\\s*(</?(?:ul|li)>)\\s*", "$1");
    }

    /** The markup listMarkup() returns for these items; an item with a sub-list is its lead-in followed by another list(). */
    static String list(String... items) {
        return "<ul><li>" + String.join("</li><li>", items) + "</li></ul>";
    }

    static List<String> paragraphs(String html) {
        return Pattern.compile("<p>(.*?)</p>", Pattern.DOTALL).matcher(html).results().map(m -> m.group(1).strip()).toList();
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
