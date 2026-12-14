package com.qilinfish.website.controller;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * product-plans B5, F2: an empty setting (SUBSCRIPTION_SERVER_URL= in .env, or the property set to "") is not "missing"
 * to Spring, so the controller itself must fall back to the real address; the button must not go to the site's own "/".
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "qilinfish.articles.dir=src/test/resources/articles",
    "qilinfish.demo.zh=test-zh-solo:E1",
    "qilinfish.demo.en=test-en-image:E1",
    "qilinfish.survey.db-path=target/test-survey.db",
    "qilinfish.mail.enabled=false",
    "qilinfish.subscription-server.url="
})
class ProductsContentBlankUrlTest {

    @Autowired
    TestRestTemplate http;

    @Test
    void anEmptySettingGivesTheRealServer() {
        for (String path : new String[] { "/products/content", "/en/products/content" }) {
            assertThat(http.getForObject(path, String.class)).as(path)
                .contains("id=\"plan-cta-early-access\" href=\"https://trunifact.qilinfish.com/\"")
                .doesNotContain("id=\"plan-cta-early-access\" href=\"/\"");
        }
    }

    @Test
    void nullEmptyAndBlankGiveTheDefaultAndASlashIsNotDoubled() {
        String real = "https://trunifact.qilinfish.com/";
        assertThat(ProductsController.subscribeUrl(null)).isEqualTo(real);
        assertThat(ProductsController.subscribeUrl("")).isEqualTo(real);
        assertThat(ProductsController.subscribeUrl("   ")).isEqualTo(real);
        assertThat(ProductsController.subscribeUrl(" \t\n")).isEqualTo(real);
        assertThat(ProductsController.subscribeUrl("http://127.0.0.1:18282")).isEqualTo("http://127.0.0.1:18282/");
        assertThat(ProductsController.subscribeUrl(" http://127.0.0.1:18282// ")).isEqualTo("http://127.0.0.1:18282/");
    }
}
