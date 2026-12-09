package com.qilinfish.website.config;

import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/**
 * legalLinks — true when the footer links to /terms, /privacy and /refund (only with a legal name, F9).
 */
@ControllerAdvice
public class LegalModelAdvice {

    private final LegalInfo legal;

    public LegalModelAdvice(LegalInfo __legal) {
        this.legal = __legal;
    }

    @ModelAttribute
    public void addLegalFields(Model __model) {
        __model.addAttribute("legalLinks", legal.isPublished());
    }
}
