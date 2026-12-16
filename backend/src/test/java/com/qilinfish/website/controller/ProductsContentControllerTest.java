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
 * The Trunifact product page /products/content (landing-page B1–B11; the plan table product-plans B2–B6, F6).
 * No qilinfish.subscription-server.url here: the buttons must go to the default, the real server (product-plans F2).
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "qilinfish.articles.dir=src/test/resources/articles",
    "qilinfish.survey.db-path=target/test-survey.db",
    "qilinfish.mail.enabled=false"
})
class ProductsContentControllerTest {

    static final String ZH_TITLE = "飛越你的認知，就從獨一無二的事實開始。";
    static final String EN_TITLE = "Soar beyond what you know, starting with one-of-a-kind facts.";
    static final String ZH_SUB = "寫下您想弄懂的事。Trunifact 為您網羅、整理資料，附上原文；想法由您自己寫。";
    static final String EN_SUB = "Write down what you want to understand. Trunifact gathers and organizes the material for you, with the source text attached; you write your own ideas.";
    static final String ZH_BUTTON = "<a class=\"qf-btn qf-btn--primary\" id=\"plan-cta-early-access\" href=\"https://trunifact.qilinfish.com/\">訂閱 Early Access <span class=\"arr\">→</span></a>";
    static final String EN_BUTTON = "<a class=\"qf-btn qf-btn--primary\" id=\"plan-cta-early-access\" href=\"https://trunifact.qilinfish.com/en/\">Subscribe to Early Access <span class=\"arr\">→</span></a>";
    static final String ZH_HERO_BUTTON = "<a class=\"qf-btn qf-btn--primary\" id=\"hero-cta\" href=\"https://trunifact.qilinfish.com/\">訂閱 Early Access <span class=\"arr\">→</span></a>";
    static final String EN_HERO_BUTTON = "<a class=\"qf-btn qf-btn--primary\" id=\"hero-cta\" href=\"https://trunifact.qilinfish.com/en/\">Subscribe to Early Access <span class=\"arr\">→</span></a>";

    @Autowired
    TestRestTemplate http;

    @Test
    void theTabTitleAndH1AreTheHeadlineTheDescriptionIsTheSubtitle() {
        // B11, D2, D8: the headlines word for word; B2: the first screen's button goes where the plan table's button goes
        String zh = ok("/products/content");
        assertThat(zh).contains("<title>" + ZH_TITLE + " — 麒麟魚 Qilinfish Studio</title>", "<h1 class=\"sc-title\">" + ZH_TITLE + "</h1>",
            "<meta name=\"description\" content=\"" + ZH_SUB + "\">", ZH_HERO_BUTTON, ZH_BUTTON);
        assertThat(zh).doesNotContain("survey/content", "trunifact.qilinfish.com/en/");
        String en = ok("/en/products/content");
        assertThat(en).contains("<html lang=\"en\"", "<title>" + EN_TITLE + " — Qilinfish Studio</title>", "<h1 class=\"sc-title\">" + EN_TITLE + "</h1>",
            "<meta name=\"description\" content=\"" + EN_SUB + "\">", EN_HERO_BUTTON, EN_BUTTON);
        assertThat(en).doesNotContain("survey/content");
        // product-plans B6: the survey page itself stays and still opens
        ok("/survey/content");
        ok("/en/survey/content");
    }

    @Test
    void sixPartsInOrderAndThePlanTable() {
        // B1, B2, F3: the first screen, then the five other parts, no eyebrows; product-plans B2, B3: the table's header and five rows
        String zh = ok("/products/content");
        assertThat(zh).containsSubsequence("<div class=\"pc-name\">Trunifact</div>", ZH_TITLE + "</h1>", ZH_SUB, ZH_HERO_BUTTON,
            "<small>Windows · AI 自備</small>", "data-pc-lz=\"lz\"",
            "<h2 class=\"pd-h2\">也能只讀您自己的檔案</h2>", "data-pc-lz=\"dz\"", "<p class=\"pc-note\">示範資料，檔案內容是虛構的。</p>",
            "<h2 class=\"pd-h2\">把一個主題，逐筆驗證</h2>", "data-pc-lz=\"bz\"",
            "<h2 class=\"pd-h2\">原文由程式取下，不是 AI 寫的</h2>", "<b>找</b><p>AI 找出哪一句和您的問題有關。</p>",
            "<b>取</b><p>程式從來源取下那一句，不是 AI 重打的字。</p>", "<b>對</b><p>原文就在旁邊，由您對照、判斷。</p>",
            "<h2 class=\"pd-h2\">開始之前</h2>", "<b>一台 Windows 電腦</b>", "<b>自己的 AI</b>", "另外需要 Parallel 的 key。", "<b>安裝時會看到警告</b>",
            "<section class=\"sv-section sv-section--flush\" id=\"plans\">", "<h2 class=\"pd-h2\">方案</h2>",
            "<div class=\"bl-table pc-plans\">",
            "<th scope=\"col\">項目</th>", "<th scope=\"col\">Trunifact Early Access</th>",
            "<th scope=\"row\">價格</th>", "<td>每月 US$5；含稅的實際金額以 Paddle 結帳畫面為準</td>",
            "<th scope=\"row\">電腦台數</th>", "<td>1 台；在新的電腦啟用後，舊的那台停止使用</td>",
            "<th scope=\"row\">平台</th>", "<td>Windows 電腦上的桌面程式</td>",
            "<th scope=\"row\">用途</th>", "<td>學習區、腦力激盪區</td>",
            "<th scope=\"row\">AI</th>", "<td>不包含。用您自己的 API key 或本機模型；AI 的費用直接付給 AI 服務</td>",
            "<td></td>", ZH_BUTTON, "</table>", "</main>");
        // D5: the two old parts and the old demo are gone; no eyebrows (F3); product-plans B1: no pay or stage parts
        assertThat(zh).doesNotContain("sv-eb", "為什麼平常做不到", "實際案例", "pc-demo", "pc-chain", "pc-steps", "bl-card", "data-ev-marks",
            "怎麼付費", "還沒開放", "pc-pay", "pd-stage", "pd-scenes", "買斷", "維護合約", "也附上它的限度");
        String en = ok("/en/products/content");
        assertThat(en).containsSubsequence("<div class=\"pc-name\">Trunifact</div>", EN_TITLE + "</h1>", EN_SUB, EN_HERO_BUTTON,
            "<small>Windows · bring your own AI</small>", "data-pc-lz=\"lz\"",
            "<h2 class=\"pd-h2\">It can also read only your own files</h2>", "data-pc-lz=\"dz\"", "<p class=\"pc-note\">Sample data. The file contents are made up.</p>",
            "<h2 class=\"pd-h2\">Verify a topic, claim by claim</h2>", "data-pc-lz=\"bz\"",
            "<h2 class=\"pd-h2\">The program takes the source text. The AI does not write it.</h2>", "<b>Find</b>", "<b>Take</b>", "<b>Check</b>",
            "<h2 class=\"pd-h2\">Before you start</h2>", "<b>A Windows computer</b>", "<b>Your own AI</b>", "<b>You will see a warning when you install</b>",
            "id=\"plans\"", "<h2 class=\"pd-h2\">Plans</h2>",
            "<th scope=\"col\">Item</th>", "<th scope=\"col\">Trunifact Early Access</th>",
            "<th scope=\"row\">Price</th>", "<td>US$5 per month; the amount you actually pay, including tax, is the amount shown at Paddle&#39;s checkout</td>",
            "<th scope=\"row\">Computers</th>", "<td>One computer; activating on a new computer stops the old one</td>",
            "<th scope=\"row\">Platform</th>", "<td>A desktop program for Windows computers</td>",
            "<th scope=\"row\">Use</th>", "<td>Learning zone, Brainstorming zone</td>",
            "<th scope=\"row\">AI</th>", "<td>Not included. Use your own API key or a local model; you pay the AI service directly</td>",
            "<td></td>", EN_BUTTON, "</table>", "</main>");
        assertThat(en).doesNotContain("sv-eb", "Why it usually can", "Real examples", "pc-demo", "bl-card", "How you pay", "Maintenance Agreement",
            "and its limits", "click");
    }

    @Test
    void theThreeDemosAreLinksToTheirPanels() {
        // B3, B4: every row is a link to its panel (without JavaScript it jumps there; qilinfish.js turns it into a button)
        String zh = ok("/products/content");
        // B5: 「RAG 是什麼」, four rows, each source with its title and link
        assertThat(zh).containsSubsequence("<p class=\"pc-lz__k\">想弄懂的事：RAG 是什麼（點一列看原文）</p>",
            "<a class=\"pc-lz__row\" href=\"#lz-E4\" aria-controls=\"lz-E4\" data-pc-row=\"E4\"", "<b>Microsoft</b> 稱它是模式<sup>[E4]</sup></a>",
            "href=\"#lz-E6\"", "<b>IBM</b> 稱它是架構", "href=\"#lz-E5\"", "<b>Twilio</b> 稱它是技術", "href=\"#lz-E1\"", "<b>Google Cloud</b> 稱它是 AI 框架",
            "<div class=\"pc-lz__panel\" id=\"lz-E4\" data-pc-panel>", "<p class=\"pc-lz__k\">E4 原文引句</p>",
            "<p class=\"pc-lz__q\">Retrieval augmented generation (RAG) is a pattern that combines search with large language models (LLMs) so responses are grounded in your data.</p>",
            "<p class=\"pc-lz__src\">Retrieval augmented generation (RAG) and indexes in Microsoft Foundry - Microsoft Foundry<br><a href=\"https://learn.microsoft.com/",
            "target=\"_blank\" rel=\"noopener\">learn.microsoft.com</a></p>",
            "id=\"lz-E6\"", "id=\"lz-E5\"", "id=\"lz-E1\"");
        // B6: the Data zone shows both files' sentences at once under the "compare" line
        assertThat(zh).containsSubsequence("<div class=\"pc-lz pc-lz--compare\" data-pc-lz=\"dz\" data-pc-compare=\"true\">",
            "我想弄懂公司的報帳規定", "<p class=\"pc-lz__sub\">公司的費用報帳規定</p>",
            "href=\"#dz-f1\"", "2026 報帳須知.pdf", "href=\"#dz-f2\"", "員工手冊.docx",
            "<p class=\"pc-lz__flag\">兩個以上的檔都寫到，請對照</p>",
            "id=\"dz-f1\"", "費用發生後 14 日內提出", "id=\"dz-f2\"", "費用發生後 30 日內提出申請");
        assertThat(zh).doesNotContain("找不到相關詞彙", "差旅規定");
        // B7, D7: the CoreWeave row, the source sentence, the corrected sentence word for word, the three numbers
        assertThat(zh).containsSubsequence("data-pc-lz=\"bz\"", "CoreWeave 的承諾合約收入占總收入比例在 2025、2024、2023 年分別為 98%、96%、88%",
            "超過 2,500 家獨立供應者從超過 34,000 個客戶帳戶取得收入",
            "<p class=\"pc-lz__k\">原始頁面的句子（程式取下）</p>", "committed contracts accounted for <mark>over</mark> 98%, 96% and 88% of our revenue",
            "<p class=\"pc-lz__k\">對照原文後，改成</p>", "<p class=\"pc-lz__q\">2023、2024、2025 年承諾合約占營收<mark>超過</mark> 88%、96%、98%。</p>",
            "<p class=\"pc-lz__k\">對照原文，數字一致</p>",
            "<p class=\"pc-stats\"><span><b>3</b> 個問題</span><span><b>39</b> 個原始頁面</span><span><b>46</b> 筆說法，每一筆都附原文</span></p>");
        // B5: the English page has another, English learning record; F8: the topic is the program's own output
        String en = ok("/en/products/content");
        assertThat(en).containsSubsequence("What you want to understand: What is RAG? (select a row to see the source text)",
            "href=\"#lz-E3\"", "<b>Twilio</b> calls it a technique.<sup>[E3]</sup>", "href=\"#lz-E7\"", "<b>AWS</b> calls it a technique.",
            "<p class=\"pc-lz__k\">E3 Quote</p>",
            "<p class=\"pc-lz__sub\">expense claims</p>", "<p class=\"pc-lz__flag\">Two or more files cover this; compare them</p>",
            "within 14 days", "within 30 days",
            "<p class=\"pc-lz__k\">After checking the source text, changed to</p>",
            "<p class=\"pc-stats\"><span><b>3</b> questions</span><span><b>39</b> source pages</span><span><b>46</b> claims, each with its source text</span></p>");
        // F5: the product page loads the new script
        assertThat(zh).contains("/js/qilinfish.js?v=20261216-landing", "/css/qilinfish.css?v=20261216-landing");
    }

    @Test
    void noWritingToolWordsNoArticleLinksAndNoChineseInTheEnglishContent() {
        // B9: no article-writing wording and no link to an article (the navbar's "Articles" goes to /blog, the list)
        for (String path : new String[] { "/products/content", "/en/products/content" }) {
            String main = main(ok(path));
            assertThat(main).as(path).doesNotContain("寫文章", "做文章", "做成文章", "article writing", "write articles", "/blog/");
        }
        // B10: the English content has no Chinese character (the navbar's brand name is outside <main>)
        assertThat(main(ok("/en/products/content"))).doesNotContainPattern("[\\u3400-\\u9fff\\uf900-\\ufaff\\u3000-\\u303f\\uff00-\\uffef]");
    }

    @Test
    void thePriceIsOnlyInThePlanTablesPriceRowAndNoUntranslatedKey() {
        // B8, product-plans F6: on the product page the amount appears only in the plan table's price row; the entry page has none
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

    private static String main(String __page) {
        return __page.substring(__page.indexOf("<main"), __page.indexOf("</main>"));
    }

    private String ok(String __path) {
        ResponseEntity<String> r = http.getForEntity(__path, String.class);
        assertThat(r.getStatusCode()).as(__path).isEqualTo(HttpStatus.OK);
        return r.getBody();
    }
}
