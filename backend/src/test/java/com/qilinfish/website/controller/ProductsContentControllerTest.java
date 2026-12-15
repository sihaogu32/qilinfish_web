package com.qilinfish.website.controller;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The article-app product page /products/content (content-product B8–B12, product-plans B1–B6, F6).
 * No qilinfish.subscription-server.url here: the button must go to the default, the real server (F2).
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "qilinfish.articles.dir=src/test/resources/articles",
    "qilinfish.demo.zh=test-zh-solo:E1",
    "qilinfish.demo.en=test-en-image:E1",
    "qilinfish.survey.db-path=target/test-survey.db",
    "qilinfish.mail.enabled=false"
})
class ProductsContentControllerTest {

    static final String ZH_BUTTON = "<a class=\"qf-btn qf-btn--primary\" id=\"plan-cta-early-access\" href=\"https://trunifact.qilinfish.com/\">訂閱 Early Access <span class=\"arr\">→</span></a>";
    static final String EN_BUTTON = "<a class=\"qf-btn qf-btn--primary\" id=\"plan-cta-early-access\" href=\"https://trunifact.qilinfish.com/en/\">Subscribe to Early Access <span class=\"arr\">→</span></a>";

    @Autowired
    TestRestTemplate http;

    @Test
    void bothLanguagesHaveTheTitleAndTheSubscribeButtonToTheDefaultServer() {
        // product-plans B4, B5, F2: without the setting the buttons go to https://trunifact.qilinfish.com/ ; B6: no survey link
        // subscription-english behaviour 8, D1: the English button goes to .../en/ , the Chinese one stays .../
        String zh = ok("/products/content");
        assertThat(zh).contains("<h1 class=\"sc-title\">每個事實都附原文，也附上它的限度</h1>", "<title>每個事實都附原文，也附上它的限度 — 麒麟魚 Qilinfish Studio</title>",
            ZH_BUTTON);
        assertThat(zh).doesNotContain("survey/content", "trunifact.qilinfish.com/en/");
        String en = ok("/en/products/content");
        assertThat(en).contains("<h1 class=\"sc-title\">Every fact comes with its source — and its limits</h1>", EN_BUTTON,
            "<html lang=\"en\"");
        assertThat(en).doesNotContain("survey/content");
        // B6: the survey page itself stays and still opens
        ok("/survey/content");
        ok("/en/survey/content");
    }

    @Test
    void fourPartsInOrderWithTheExcerptBothRowsOfStepsAndThePlanTable() {
        // product-plans B1–B3: demo, why, real examples, plans; the plan table has its header and five rows in order
        String zh = ok("/products/content");
        assertThat(zh).containsSubsequence("每個事實都附原文，也附上它的限度</h1>", "這篇沒有對應的英文文章。", "[1]",
            "為什麼平常做不到", ">查資料<", ">寫稿<", ">配圖<", ">排版<", ">上線<", "出處連結就斷一次",
            ">提問<", ">研究<", ">查核<", ">大綱<", ">製作<", ">驗收<", ">成品<",
            "實際案例",
            "<section class=\"sv-section sv-section--flush\" id=\"plans\">",
            "<div class=\"sv-eb\">PLANS // what the subscription includes</div>", "<h2 class=\"pd-h2\">方案</h2>",
            "<div class=\"bl-table pc-plans\">",
            "<th scope=\"col\">項目</th>", "<th scope=\"col\">Trunifact Early Access</th>",
            "<th scope=\"row\">價格</th>", "<td>每月 US$5；含稅的實際金額以 Paddle 結帳畫面為準</td>",
            "<th scope=\"row\">電腦台數</th>", "<td>1 台；在新的電腦啟用後，舊的那台停止使用</td>",
            "<th scope=\"row\">平台</th>", "<td>Windows 電腦上的桌面程式</td>",
            "<th scope=\"row\">用途</th>", "<td>學習區、腦力激盪區</td>",
            "<th scope=\"row\">AI</th>", "<td>不包含。用您自己的 API key 或本機模型；AI 的費用直接付給 AI 服務</td>",
            "<td></td>", ZH_BUTTON, "</table>", "</main>");
        // the two old parts are gone (product-plans B1, D3)
        assertThat(zh).doesNotContain("怎麼付費", "PRICING // how it is paid for", "訂閱制，按月付費", "方案依功能分級", "AI 由您自備",
            "還在打磨", "還沒開放", "說說您怎麼確認出處", "pc-pay", "pd-stage");
        assertThat(zh).doesNotContain("pd-scenes", "class=\"pd-scene\"");   // no scenario cards
        assertThat(zh).doesNotContain("買斷", "維護合約");
        String en = ok("/en/products/content");
        assertThat(en).containsSubsequence("Every fact comes with its source — and its limits</h1>",
            "This paragraph is test content for checking paragraphs, line height and citation styles.", "[1]", "Why it usually can",
            "Real examples", "id=\"plans\"", "<div class=\"sv-eb\">PLANS // what the subscription includes</div>", "<h2 class=\"pd-h2\">Plans</h2>",
            "<th scope=\"col\">Item</th>", "<th scope=\"col\">Trunifact Early Access</th>",
            "<th scope=\"row\">Price</th>", "<td>US$5 per month; the amount you actually pay, including tax, is the amount shown at Paddle&#39;s checkout</td>",
            "<th scope=\"row\">Computers</th>", "<td>One computer; activating on a new computer stops the old one</td>",
            "<th scope=\"row\">Platform</th>", "<td>A desktop program for Windows computers</td>",
            "<th scope=\"row\">Use</th>", "<td>Learning zone, Brainstorming zone</td>",
            "<th scope=\"row\">AI</th>", "<td>Not included. Use your own API key or a local model; you pay the AI service directly</td>",
            "<td></td>", EN_BUTTON, "</table>", "</main>");
        assertThat(en).doesNotContain("How you pay", "PRICING // how it is paid for", "A monthly subscription", "tiered by features",
            "still being refined", "not open for use", "Tell us how you check your sources", "pc-pay", "pd-stage",
            "Maintenance Agreement", "Buy it once");
    }

    @Test
    void thePriceIsOnlyInThePlanTablesPriceRowAndNoUntranslatedKey() {
        // F6: on the product page the amount appears only in the plan table's price row; the entry page still has none (B9)
        String[][] pages = {
            { "/products/content", "<td>每月 US$5；含稅的實際金額以 Paddle 結帳畫面為準</td>" },
            { "/en/products/content", "<td>US$5 per month; the amount you actually pay, including tax, is the amount shown at Paddle&#39;s checkout</td>" } };
        for (String[] p : pages) {
            String page = ok(p[0]);
            assertThat(page).as(p[0]).contains(p[1]);
            String outsideThePriceCell = page.replace(p[1], "");
            assertThat(outsideThePriceCell).as(p[0]).doesNotContain("US$", "$150", "$30", "$5", "150 美元", "30 美元", "5 美元");
            assertThat(page).as(p[0]).doesNotContainPattern("[#>\"\\s]pc\\.[a-z]");
        }
        for (String path : new String[] { "/products", "/en/products" }) {
            assertThat(ok(path)).as(path).doesNotContain("US$", "$150", "$30", "$5", "150 美元", "30 美元", "5 美元");
        }
    }

    @Test
    void theTemplateAndControllerHaveNoSubscriptionServerPathOrPlanId() throws IOException {
        // product-plans B5: the address is a setting and the plan ids are in the settings; no server paths in code or template
        for (String file : new String[] { "src/main/resources/templates/products_content.html",
                "src/main/java/com/qilinfish/website/controller/ProductsController.java" }) {
            String src = Files.readString(Path.of(file), StandardCharsets.UTF_8);
            assertThat(src).as(file).doesNotContain("/subscribe", "/checkout", "?plan=", "early-access", "/thanks", "survey/content");
        }
    }

    @Test
    void theDemoIsARealParagraphWithItsEvidenceFromThePackage() {
        // article-evidence B14–B17: the paragraph and its evidence come from the package (qilinfish.demo); same panel as the blog
        String zh = ok("/products/content");
        assertThat(zh).contains("<div class=\"pc-demo-wrap\" data-ev-marks=\"這段話的出處\">",
            "<div class=\"pc-demo__hint\">點編號，看這段話的出處</div>",
            // F7: without JavaScript the [n] goes to the article page's reference list
            "<p>這篇沒有對應的英文文章。<sup class=\"cite\" data-e=\"E1\"><a href=\"/blog/test-zh-solo#r1\">[1]</a></sup></p>",
            "/js/qilinfish.js?v=20261105-evidence");
        assertThat(zh).containsSubsequence("<template data-ev-src=\"E1\">", "<b>測試出版者</b>", ">原文引句<",
            "<p class=\"ev-tr\">這是測試用的引句。</p>", ">限定條件<", "測試用的限定條件：只代表測試資料。", ">原始網址<",
            "<a href=\"https://example.com/report.pdf\" rel=\"noopener\" target=\"_blank\">", "</template>");
        assertThat(zh).contains("<meta name=\"description\" content=\"把一個主題做成內容，每個事實都附原文，也寫明來源只支持到哪裡：點文章裡的編號，就看得到原文引句、限定條件和原始網址。\">");
        // the old hand-written demo is gone
        assertThat(zh).doesNotContain("Ipsos", "pc-sent", "pc-ev", "data-ev=", "點一句");
        String en = ok("/en/products/content");
        assertThat(en).contains("data-ev-marks=\"Sources for this passage\"",
            "<div class=\"pc-demo__hint\">Click a number to see the source behind the passage</div>",
            "<a href=\"/en/blog/test-en-image#r1\">[1]</a>", ">Quote<", ">Qualifiers<", ">Source URL<",
            "click a number in an article to see the original quote");
        assertThat(en).doesNotContain("Stanford", "click a sentence", "中文：");
    }

    @Test
    void realExamplesAreTheArticlesWithEvidenceMarksInThePageLanguage() {
        String zh = ok("/products/content");
        assertThat(zh).containsSubsequence("實際案例", "<a class=\"bl-card\" href=\"/blog/test-zh-solo\">",
            "src=\"/articles/test-zh-solo/media/", "2026-", "id=\"plans\"");
        // test-zh-video has <sup class="cite"> without data-e; the English article is not on the Chinese page
        assertThat(zh).doesNotContain("/blog/test-zh-video", "test-en-image");
        String en = ok("/en/products/content");
        assertThat(en).containsSubsequence("Real examples", "<a class=\"bl-card\" href=\"/en/blog/test-en-image\">", "id=\"plans\"");
        assertThat(en).doesNotContain("test-zh-solo", "test-zh-video");
    }

    private String ok(String __path) {
        ResponseEntity<String> r = http.getForEntity(__path, String.class);
        assertThat(r.getStatusCode()).as(__path).isEqualTo(HttpStatus.OK);
        return r.getBody();
    }
}
