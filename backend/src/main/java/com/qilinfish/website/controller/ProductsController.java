package com.qilinfish.website.controller;

import com.qilinfish.website.config.LangLocaleResolver;
import com.qilinfish.website.model.ScenarioModel;
import com.qilinfish.website.repository.LandingDemoRepository;
import com.qilinfish.website.vb.ProductsContentViewBinder;
import com.qilinfish.website.vb.ProductsIndexViewBinder;
import com.qilinfish.website.vb.ProductsViewBinder;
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
 * /products is the entry page to the two products (i18n/products_index*.properties, pe. keys);
 * /products/verify the verification product page, moved there unchanged (i18n/products*.properties);
 * /products/content the Trunifact product page (i18n/products_content*.properties, pc. keys; demos in resources/landing/).
 */
@Controller
public class ProductsController {

    private final MessageSource messages;
    private final LandingDemoRepository demos;   // the product page's three demos, read once at start-up (landing-page B15)

    /** product-plans B5, F2: the subscription server when the setting is missing or blank. The only place this address is written. */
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

    /** The entry page (spec B1–B6): two still cards (picture, title, link), both AI-made pictures that say so (D63). */
    @GetMapping("/products")
    public String renderProductsIndex(Model __model, Locale __locale) {
        ProductsIndexViewBinder vb = new ProductsIndexViewBinder();
        vb.setCards(List.of(
            new ProductsIndexViewBinder.Card(msg("pe.verify.title", __locale),
                "report_clean.jpg", msg("pe.verify.alt", __locale), true, "/products/verify"),
            new ProductsIndexViewBinder.Card(msg("pe.content.title", __locale),
                "content_clean.jpg", msg("pe.content.alt", __locale), true, "/products/content")
        ));
        __model.addAttribute("vb", vb);
        return "products_index";
    }

    @GetMapping("/products/verify")
    public String renderProducts(Model __model, Locale __locale) {
        ProductsViewBinder vb = new ProductsViewBinder();
        vb.setHeroTitle(msg("products.hero.title", __locale));
        vb.setHeroSubtitle(msg("products.hero.subtitle", __locale));

        vb.setScenarios(List.of(
            new ScenarioModel(msg("products.scene.brief", __locale), "verify", "scene_brief"),
            new ScenarioModel(msg("products.scene.agent", __locale), "verify", "scene_agent"),
            new ScenarioModel(msg("products.scene.explain", __locale), "explain", "scene_explain"),
            new ScenarioModel(msg("products.scene.legacy", __locale), "inventory", "scene_legacy")
        ));

        __model.addAttribute("vb", vb);
        __model.addAttribute("activeNav", "products");
        return "products";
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
