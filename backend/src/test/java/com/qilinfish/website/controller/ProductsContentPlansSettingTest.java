package com.qilinfish.website.controller;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * product-plans B4, B5, B8: the subscription server's address and the plan list are settings; landing-page B2: the first
 * screen's button goes to the same address.
 * The address here ends with a slash (it is not doubled); a second plan id adds a column and a button without
 * changing the template or the controller (this test gives the second plan no copy, so its cells show the keys).
 */
@AutoConfigureTestRestTemplate
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "qilinfish.articles.dir=src/test/resources/articles",
    "qilinfish.mail.enabled=false",
    "qilinfish.subscription-server.url=http://127.0.0.1:18282/",
    "qilinfish.plans=early-access,second"
})
class ProductsContentPlansSettingTest {

    @Autowired
    TestRestTemplate http;

    @Test
    void theButtonsGoToTheSetAddressAndEveryPlanIdIsAColumn() {
        // subscription-english behaviour 8, D1: the Chinese buttons go to <url>/ , the English ones to <url>/en/
        String[][] pages = { { "/products/content", "http://127.0.0.1:18282/" }, { "/en/products/content", "http://127.0.0.1:18282/en/" } };
        for (String[] p : pages) {
            String path = p[0];
            String page = http.getForObject(path, String.class);
            assertThat(page).as(path).contains(
                "id=\"plan-cta-early-access\" href=\"" + p[1] + "\"",
                "id=\"plan-cta-second\" href=\"" + p[1] + "\"",
                "id=\"hero-cta\" href=\"" + p[1] + "\"");
            assertThat(page).as(path).doesNotContain("trunifact.qilinfish.com", "http://127.0.0.1:18282//");
            assertThat(page).as(path).containsSubsequence("<th scope=\"col\">Trunifact Early Access</th>",
                "<th scope=\"col\">pc.plans.second.name</th>", "<td>pc.plans.second.row.1</td>", "<td>pc.plans.second.row.5</td>");
        }
    }
}
