package com.qilinfish.website.controller;

import com.qilinfish.website.service.ContactRateLimiter;
import com.qilinfish.website.service.MutableClock;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.bean.override.convention.TestBean;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

import java.time.Clock;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/** site-security B1–B5 end to end through the real form, with a fake mail sender and a clock the test moves. */
@AutoConfigureTestRestTemplate
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "qilinfish.articles.dir=src/test/resources/articles",
    "qilinfish.mail.enabled=true",
    "spring.mail.host=127.0.0.1"
})
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class ContactLimitTest {

    static final String ZH = "這一小時內寄出的訊息已達上限，這則訊息沒有寄出。請直接寫信到 qilinfish@qilinfish.com，您填的內容還留在表單裡。";
    static final String EN = "The limit of messages for this hour has been reached, so this message was not sent. Please email qilinfish@qilinfish.com directly. What you typed is still in the form.";

    static final MutableClock CLOCK = new MutableClock();

    @TestBean Clock clock;                      // ContactRateLimiter takes it instead of the system clock
    @MockitoBean JavaMailSender mailSender;
    @Autowired ContactRateLimiter rateLimiter;
    @Autowired TestRestTemplate rest;

    static Clock clock() {
        return CLOCK;
    }

    @BeforeEach
    void resetClock() {
        CLOCK.reset();
    }

    ResponseEntity<String> post(String __path, String __ip, String __name) {
        HttpHeaders h = new HttpHeaders();
        h.setContentType(MediaType.APPLICATION_FORM_URLENCODED);
        if (__ip != null) h.set("CF-Connecting-IP", __ip);
        MultiValueMap<String, String> f = new LinkedMultiValueMap<>();
        f.add("name", __name);
        f.add("email", "visitor@example.com");
        f.add("subject", "保留的主旨");
        f.add("message", "限次數測試 message body");
        return rest.postForEntity(__path, new HttpEntity<>(f, h), String.class);
    }

    int status(String __path, String __ip) {
        return post(__path, __ip, "n").getStatusCode().value();
    }

    @Test
    void sixthFromOneSourceIsRefusedWithTheSpecTextAndTheInputKept() {
        for (int i = 0; i < 3; i++) assertThat(status("/contact", "203.0.113.1")).isEqualTo(200);
        for (int i = 0; i < 2; i++) assertThat(status("/en/contact", "203.0.113.1")).isEqualTo(200);

        ResponseEntity<String> zh = post("/contact", "203.0.113.1", "保留的姓名");
        assertThat(zh.getStatusCode().value()).isEqualTo(429);
        assertThat(zh.getBody()).contains("&gt; " + ZH, "class=\"qf-form-status err\"",
            "value=\"保留的姓名\"", "value=\"visitor@example.com\"", "value=\"保留的主旨\"", ">限次數測試 message body</textarea>");
        ResponseEntity<String> en = post("/en/contact", "203.0.113.1", "Kept Name");
        assertThat(en.getStatusCode().value()).isEqualTo(429);
        assertThat(en.getBody()).contains("&gt; " + EN, "value=\"Kept Name\"", ">限次數測試 message body</textarea>");

        verify(mailSender, times(5)).send(any(SimpleMailMessage.class));
        assertThat(status("/contact", "203.0.113.2")).isEqualTo(200);
    }

    @Test
    void the21stInTotalIsRefusedForEveryone() {
        for (int i = 0; i < 20; i++) assertThat(status("/contact", "198.51.100." + i)).isEqualTo(200);
        ResponseEntity<String> r = post("/en/contact", "198.51.100.200", "Kept");
        assertThat(r.getStatusCode().value()).isEqualTo(429);
        assertThat(r.getBody()).contains("&gt; " + EN, "value=\"Kept\"");
        verify(mailSender, times(20)).send(any(SimpleMailMessage.class));
    }

    @Test
    void invalidFormDoesNotCount() {
        for (int i = 0; i < 10; i++) {
            ResponseEntity<String> r = post("/contact", "203.0.113.9", "");   // name missing
            assertThat(r.getStatusCode().value()).isEqualTo(200);
            assertThat(r.getBody()).contains("請檢查必填欄位").doesNotContain(ZH);
        }
        for (int i = 0; i < 5; i++) assertThat(status("/contact", "203.0.113.9")).isEqualTo(200);
        assertThat(status("/contact", "203.0.113.9")).isEqualTo(429);
        verify(mailSender, times(5)).send(any(SimpleMailMessage.class));
    }

    @Test
    void failedSendStillCounts() {
        doThrow(new MailSendException("fake outage")).when(mailSender).send(any(SimpleMailMessage.class));
        for (int i = 0; i < 5; i++) assertThat(post("/contact", "203.0.113.5", "n").getBody()).contains("寄信暫時失敗");
        reset(mailSender);
        assertThat(status("/contact", "203.0.113.5")).isEqualTo(429);
        verify(mailSender, times(0)).send(any(SimpleMailMessage.class));
    }

    @Test
    void ipv6SameSlash64SharesTheAllowance() {
        for (int i = 1; i <= 5; i++) assertThat(status("/contact", "2001:db8:aa:bb::" + i)).isEqualTo(200);
        assertThat(status("/contact", "2001:db8:aa:bb:ffff::1")).isEqualTo(429);
        assertThat(status("/contact", "2001:db8:aa:bc::1")).isEqualTo(200);
    }

    @Test
    void withoutTheHeaderTheConnectionAddressCounts() {
        for (int i = 0; i < 5; i++) assertThat(status("/contact", null)).isEqualTo(200);
        assertThat(status("/contact", null)).isEqualTo(429);
        assertThat(status("/contact", "203.0.113.77")).isEqualTo(200);
    }

    @Test
    void afterAnHourTheSourceCanSendAgain() {
        for (int i = 0; i < 5; i++) status("/contact", "203.0.113.3");
        assertThat(status("/contact", "203.0.113.3")).isEqualTo(429);
        CLOCK.advance(Duration.ofHours(1));
        assertThat(status("/contact", "203.0.113.3")).isEqualTo(200);
        verify(mailSender, times(6)).send(any(SimpleMailMessage.class));
    }

    @Test
    void theTimerClearsHourOldEntriesWithNoNewRequest() throws Exception {
        for (int i = 0; i < 3; i++) status("/contact", "203.0.113.4");
        status("/contact", "2001:db8:1:2::1");
        assertThat(rateLimiter.held()).containsExactly(4, 2);
        CLOCK.advance(Duration.ofHours(1));
        long deadline = System.nanoTime() + Duration.ofSeconds(15).toNanos();   // the timer runs every 10 s
        while (rateLimiter.held()[0] != 0 && System.nanoTime() < deadline) Thread.sleep(200);
        assertThat(rateLimiter.held()).containsExactly(0, 0);
    }

    @Test
    void otherPagesAnswerNormallyAtTheLimit() {
        for (int i = 0; i < 20; i++) status("/contact", "198.51.100." + i);
        assertThat(rest.getForEntity("/", String.class).getStatusCode().value()).isEqualTo(200);
        assertThat(rest.getForEntity("/contact", String.class).getStatusCode().value()).isEqualTo(200);
        assertThat(rest.getForEntity("/en/about", String.class).getStatusCode().value()).isEqualTo(200);
    }
}
