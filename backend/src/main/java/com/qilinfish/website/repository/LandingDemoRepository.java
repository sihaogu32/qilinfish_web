package com.qilinfish.website.repository;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.qilinfish.website.model.LandingDemoModel;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.stereotype.Repository;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The three clickable demos of the product page (landing-page B3–B7, F1): &lt;name&gt;-&lt;lang&gt;.json for every name in
 * {@link #NAMES} and both languages, read once at start-up. A file that is missing, is not valid JSON, has a field the
 * model does not know, or has no rows stops the site; the message names every such file (B15).
 */
@Repository
public class LandingDemoRepository {

    /** The demos in page order: 1 Learning zone, 2 Data zone, 3 Brainstorming zone. */
    public static final List<String> NAMES = List.of("learning", "data", "brainstorm");

    private final ObjectMapper mapper = new ObjectMapper();   // an unknown field fails (FAIL_ON_UNKNOWN_PROPERTIES is on by default)
    private final Map<String, LandingDemoModel> demos = new LinkedHashMap<>();

    public LandingDemoRepository(ResourceLoader __loader,
                                 @Value("${qilinfish.landing.location:classpath:landing/}") String __location) {
        List<String> problems = new ArrayList<>();
        for (String name : NAMES) {
            for (String lang : List.of("zh", "en")) {
                String file = name + "-" + lang + ".json";
                Resource r = __loader.getResource(__location + file);
                if (!r.exists()) {
                    problems.add(file + ": not found");
                    continue;
                }
                try (InputStream in = r.getInputStream()) {
                    LandingDemoModel demo = mapper.readValue(in, LandingDemoModel.class);
                    String why = whatIsMissing(demo);
                    if (why != null) problems.add(file + ": " + why);
                    else demos.put(name + "-" + lang, demo);
                } catch (IOException e) {
                    problems.add(file + ": " + firstLine(e.getMessage()));
                }
            }
        }
        if (!problems.isEmpty()) {
            throw new IllegalStateException("/products/content demo files (" + __location + ") missing or broken:\n  - "
                + String.join("\n  - ", problems));
        }
    }

    /** The demo for one name in NAMES, in the page language. */
    public LandingDemoModel find(String __name, boolean __en) {
        return demos.get(__name + "-" + (__en ? "en" : "zh"));
    }

    /** null when the demo can be shown; otherwise what is missing. */
    private static String whatIsMissing(LandingDemoModel __d) {
        if (__d == null) return "empty file";
        if (blank(__d.title())) return "no title";
        if (__d.rows() == null || __d.rows().isEmpty()) return "no rows";
        for (LandingDemoModel.Row row : __d.rows()) {
            if (blank(row.id()) || blank(row.label())) return "a row without id or label";
            if (row.blocks() == null || row.blocks().isEmpty()) return "row " + row.id() + " has no blocks";
        }
        return null;
    }

    private static boolean blank(String __s) { return __s == null || __s.isBlank(); }

    private static String firstLine(String __message) {
        return __message == null ? "cannot be read" : __message.lines().findFirst().orElse(__message);
    }
}
