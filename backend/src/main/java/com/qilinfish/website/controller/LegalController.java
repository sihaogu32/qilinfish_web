package com.qilinfish.website.controller;

import com.qilinfish.website.config.LangLocaleResolver;
import com.qilinfish.website.config.LegalInfo;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.server.ResponseStatusException;

/**
 * Terms of service, privacy policy and refund policy (paddle-live behaviours 18–21).
 * Each page is one template per language, legal/<page>_zh.html and legal/<page>_en.html, because the copy is long prose.
 * The provider's legal name and the "last updated" date come from LegalInfo; without a name every page is 404 (F9).
 */
@Controller
public class LegalController {

    private final LegalInfo legal;

    public LegalController(LegalInfo __legal) {
        this.legal = __legal;
    }

    @GetMapping("/terms")
    public String renderTerms(HttpServletRequest __request, Model __model) {
        return page("terms", __request, __model);
    }

    @GetMapping("/privacy")
    public String renderPrivacy(HttpServletRequest __request, Model __model) {
        return page("privacy", __request, __model);
    }

    @GetMapping("/refund")
    public String renderRefund(HttpServletRequest __request, Model __model) {
        return page("refund", __request, __model);
    }

    private String page(String __page, HttpServletRequest __request, Model __model) {
        if (!legal.isPublished()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        __model.addAttribute("legalName", legal.getName());
        __model.addAttribute("legalUpdated", legal.getUpdated());
        __model.addAttribute("legalPage", __page);
        return "legal/" + __page + (LangLocaleResolver.isEnglish(__request) ? "_en" : "_zh");
    }
}
