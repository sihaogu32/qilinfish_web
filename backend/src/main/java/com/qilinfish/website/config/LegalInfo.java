package com.qilinfish.website.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * The provider's legal name and the one "last updated" date for the terms, privacy and refund pages
 * (paddle-live D22, F9). Set the name with qilinfish.legal.name or the LEGAL_NAME environment variable.
 * Without a name the three pages answer 404 and the footer shows no links to them.
 */
@Component
public class LegalInfo {

    private final String name;
    private final String updated;

    public LegalInfo(@Value("${qilinfish.legal.name:}") String __name,
                     @Value("${qilinfish.legal.updated}") String __updated) {
        this.name = __name == null ? "" : __name.trim();
        this.updated = __updated;
    }

    /** True when the legal name is set; only then are the pages and the footer links public. */
    public boolean isPublished() { return !name.isEmpty(); }

    public String getName() { return name; }

    public String getUpdated() { return updated; }
}
