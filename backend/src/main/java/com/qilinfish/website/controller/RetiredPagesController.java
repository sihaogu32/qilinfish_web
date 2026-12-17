package com.qilinfish.website.controller;

import com.qilinfish.website.config.LangLocaleResolver;
import com.qilinfish.website.config.LangPathFilter;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * Pages taken down by trunifact-only (B2, B3): the verification product page and the two surveys.
 * Old links go to the products page (302: the pages may come back); sending a survey answers 405.
 */
@Controller
public class RetiredPagesController {

    @GetMapping({"/products/verify", "/survey", "/survey/verify", "/survey/content"})
    public String redirectToProducts(HttpServletRequest __request) {
        return "redirect:" + (LangLocaleResolver.isEnglish(__request) ? LangPathFilter.EN_PREFIX : "") + "/products";
    }
}
