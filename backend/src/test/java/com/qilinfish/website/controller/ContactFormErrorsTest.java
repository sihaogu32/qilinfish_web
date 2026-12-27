package com.qilinfish.website.controller;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;

/**
 * blocking-fixes behaviour 11 (BF7), the server's part: a failed POST marks each wrong field and puts the focus in the first
 * one; every other contact page has no mark and no autofocus. The browser's own check is in qilinfish.js initContactForm.
 */
@AutoConfigureTestRestTemplate
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "qilinfish.articles.dir=src/test/resources/articles", "qilinfish.mail.enabled=true", "spring.mail.host=127.0.0.1"})
class ContactFormErrorsTest {

    @MockitoBean JavaMailSender mailSender;   // nothing is sent
    @Autowired TestRestTemplate rest;

    private String post(String __path, String __body) {
        HttpHeaders h = new HttpHeaders();
        h.setContentType(MediaType.APPLICATION_FORM_URLENCODED);
        return rest.postForObject(__path, new HttpEntity<>(__body, h), String.class);
    }

    /** The whole input or textarea tag of one field. */
    private static String field(String __html, String __name) {
        Matcher m = Pattern.compile("<(?:input|textarea) id=\"cf-" + __name + "\"[^>]*>").matcher(__html);
        assertThat(m.find()).as(__name).isTrue();
        return m.group();
    }

    private static void assertMarked(String __html, String __name) {
        assertThat(field(__html, __name)).contains("aria-invalid=\"true\"", "aria-describedby=\"cf-" + __name + "-err\"");
    }

    private static void assertNoMarks(String __html) {
        assertThat(__html).contains("data-contact-form").doesNotContain("is-invalid", "aria-invalid", "aria-describedby", "autofocus");
    }

    @Test
    void anEmptyPostMarksTheThreeFieldsInChinese() {
        String zh = post("/contact", "name=&email=&subject=&message=");
        for (String f : new String[] { "name", "email", "message" }) assertMarked(zh, f);
        assertThat(field(zh, "subject")).doesNotContain("aria-invalid");
        assertThat(zh.split("qf-field is-invalid", -1)).hasSize(4);
        assertThat(zh).contains("id=\"cf-name-err\">請填寫姓名。<", "id=\"cf-email-err\">請填寫有效的 Email。<",
            "id=\"cf-message-err\">請填寫訊息內容。<", "role=\"status\"", "請檢查標出的欄位。").doesNotContain("is required");
        assertThat(field(zh, "name")).contains("autofocus");
        assertThat(zh).containsOnlyOnce("autofocus=\"autofocus\"");
    }

    @Test
    void theEnglishPageKeepsItsWords() {
        assertThat(post("/en/contact", "name=&email=&message=")).contains("id=\"cf-name-err\">name is required.<",
            "id=\"cf-email-err\">please provide a valid email.<", "id=\"cf-message-err\">message body is required.<", "Please check the marked fields.");
    }

    /** interface-polish behaviours 34, 37, 38: three rows with plain names, and no "> " or "// " in front of the form's words. */
    @Test
    void theLeftColumnHasThreeRowsWithPlainNames() {
        for (String[] p : new String[][] { { "/contact", "工作時間", "網站" }, { "/en/contact", "Hours", "Website" } }) {
            String html = rest.getForObject(p[0], String.class);
            assertThat(html.split("class=\"qf-contact__row\"", -1)).as(p[0]).hasSize(4);
            assertThat(html).as(p[0]).containsSubsequence("<div class=\"k\">Email</div>", "<div class=\"k\">" + p[1] + "</div>", "<div class=\"k\">" + p[2] + "</div>")
                .doesNotContain("XXXX", "XX區", "XX District", "// EMAIL", "// HOURS", "// DOMAIN", "&gt; ");
        }
    }

    /** The words of the browser's own check are the server's (the file itself is not run here). */
    @Test
    void theScriptSaysTheSameSentence() throws Exception {
        String js = java.nio.file.Files.readString(java.nio.file.Path.of("src/main/resources/static/js/qilinfish.js"));
        assertThat(js).contains("contactError: '請檢查標出的欄位。'", "contactError: 'Please check the marked fields.'", "sending: '寄送中…'", "sending: 'Sending…'")
            .doesNotContain("> error:");
    }

    @Test
    void theFocusGoesToTheFirstWrongFieldOnly() {
        // the browser's check lets this address through, the server does not
        String email = post("/contact", "name=n&email=a..b@example.com&message=");
        assertMarked(email, "email");
        assertMarked(email, "message");
        assertThat(field(email, "name")).doesNotContain("aria-invalid");
        assertThat(field(email, "email")).contains("autofocus");
        assertThat(email).containsOnlyOnce("autofocus=\"autofocus\"");

        String message = post("/en/contact", "name=n&email=a@example.com&message=");
        assertThat(field(message, "message")).contains("autofocus");
        assertThat(message).containsOnlyOnce("autofocus=\"autofocus\"").containsOnlyOnce("aria-invalid");
    }

    @Test
    void otherContactPagesHaveNoMarksAndDoNotMoveTheFocus() {
        assertNoMarks(rest.getForObject("/contact", String.class));
        assertNoMarks(rest.getForObject("/en/contact", String.class));
        String valid = "name=n&email=a@example.com&message=hello";
        String sent = post("/contact", valid);
        assertThat(sent).contains("訊息已寄出");
        assertNoMarks(sent);
        doThrow(new MailSendException("fake outage")).when(mailSender).send(any(SimpleMailMessage.class));
        String failed = post("/contact", valid);
        assertThat(failed).contains("寄信暫時失敗");
        assertNoMarks(failed);
    }
}
