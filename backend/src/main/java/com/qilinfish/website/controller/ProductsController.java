package com.qilinfish.website.controller;

import com.qilinfish.website.config.LangLocaleResolver;
import com.qilinfish.website.config.LangPathFilter;
import com.qilinfish.website.repository.LandingDemoRepository;
import com.qilinfish.website.vb.ProductsContentViewBinder;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.MessageSource;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * /products goes to the Trunifact product page (trunifact-only B1, D12; there is no products entry page);
 * /products/content the Trunifact product page (i18n/products_content*.properties, pc. keys; demos in resources/landing/).
 */
@Controller
public class ProductsController {

    private final MessageSource messages;
    private final LandingDemoRepository demos;   // the product page's three demos, read once at start-up (landing-page B15)

    /**
     * product-plans B5, F2: the subscription server when the setting is missing or blank. The only place the plan table's
     * button address is written in code. Not the only place the host appears: templates/legal/terms_zh.html and terms_en.html
     * link https://trunifact.qilinfish.com/billing directly, and the privacy pages name the host in their text; those pages
     * do not read SUBSCRIPTION_SERVER_URL.
     */
    static final String DEFAULT_SUBSCRIPTION_SERVER_URL = "https://trunifact.qilinfish.com";

    @Value("${qilinfish.subscription-server.url:}")
    private String subscriptionServerUrl;   // product-plans B4, B5: the plan table's buttons go to <url>/, the server's entrance
    @Value("${qilinfish.plans}")
    private List<String> planIds;           // product-plans B8: one table column per plan id, in this order

    /** product-plans B2, B3: one column of the plan table; cells.get(i) is the value for row i. */
    public record PlanColumn(String id, String name, String cta, List<String> cells) {}

    public ProductsController(MessageSource __messages, LandingDemoRepository __demos) {
        this.messages = __messages;
        this.demos = __demos;
    }

    /** trunifact-only B1 (D12): one product, so /products opens the Trunifact product page (302, query string dropped). */
    @GetMapping("/products")
    public String redirectToTheProductPage(HttpServletRequest __request) {
        return "redirect:" + (LangLocaleResolver.isEnglish(__request) ? LangPathFilter.EN_PREFIX : "") + "/products/content";
    }

    /** The Trunifact product page (landing-page B1–B11; plan table product-plans B2–B8). Copy: i18n/products_content*.properties, every key pc. */
    @GetMapping("/products/content")
    public String renderContentProduct(Model __model, Locale __locale, HttpServletRequest __request) {
        ProductsContentViewBinder vb = new ProductsContentViewBinder();
        boolean en = LangLocaleResolver.isEnglish(__request);
        // landing-page B3–B7: the three demos in the page language (B5: the English page has its own learning record)
        vb.setLearning(demos.find("learning", en));
        vb.setData(demos.find("data", en));
        vb.setBrainstorm(demos.find("brainstorm", en));
        __model.addAttribute("vb", vb);
        // product-plans B2–B4, B8: rows pc.plans.row.N; one column per id in qilinfish.plans, its cells pc.plans.<id>.row.N
        List<String> rows = numbered("pc.plans.row.", __locale);
        List<PlanColumn> plans = new ArrayList<>();
        for (String id : planIds) {
            List<String> cells = new ArrayList<>();
            for (int n = 1; n <= rows.size(); n++) cells.add(msg("pc.plans." + id + ".row." + n, __locale));
            plans.add(new PlanColumn(id, msg("pc.plans." + id + ".name", __locale), msg("pc.plans." + id + ".cta", __locale), cells));
        }
        __model.addAttribute("planRows", rows);
        __model.addAttribute("plans", plans);
        // subscription-english behaviour 8, D1: the English page's buttons go to the server's English entrance <url>/en/
        // landing-page B2: the first screen's button and the plan table's button use this same address
        __model.addAttribute("subscribeUrl", subscribeUrl(subscriptionServerUrl) + (en ? "en/" : ""));
        return "products_content";
    }

    /**
     * The subscription server's entrance (B4): the setting plus "/"; the English page adds "en/" (subscription-english D1). A setting that is null,
     * empty or only spaces gives the default (an empty environment variable is not "missing" to Spring); a trailing
     * slash in the setting is not doubled.
     */
    static String subscribeUrl(String __setting) {
        String url = __setting == null || __setting.isBlank() ? DEFAULT_SUBSCRIPTION_SERVER_URL : __setting.trim();
        return url.replaceAll("/+$", "") + "/";
    }

    /** __prefix + 1, 2, ... until the key is missing. */
    private List<String> numbered(String __prefix, Locale __locale) {
        List<String> out = new ArrayList<>();
        for (int n = 1; optional(__prefix + n, __locale) != null; n++) out.add(msg(__prefix + n, __locale));
        return out;
    }

    /**
     * The message, or null when the key does not exist or is empty (unlike msg, which falls back to the key itself).
     * An English key that is missing falls back to the Chinese file, so the English file writes "key=" for "none".
     */
    private String optional(String __key, Locale __locale) {
        // a default of "" (not null): with setUseCodeAsDefaultMessage(true) a null default still returns the key
        String m = messages.getMessage(__key, null, "", __locale);
        return m == null || m.isBlank() ? null : m;
    }

    private String msg(String __key, Locale __locale) {
        return messages.getMessage(__key, null, __locale);
    }
}
