package com.qilinfish.website.repository;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.exc.UnrecognizedPropertyException;
import com.qilinfish.website.model.ArticleMapModel;
import com.qilinfish.website.model.ArticlePackageModel;
import com.qilinfish.website.model.EvidenceModel;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.nodes.Node;
import org.jsoup.nodes.Range;
import org.jsoup.parser.Parser;
import org.jsoup.select.Elements;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Repository;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Reads every article package under qilinfish.articles.dir once, at start-up.
 * A package is a folder <slug>/ holding article.json, body.html and media/ (see README, "文章包"),
 * and evidence.json when body.html has evidence marks (article-evidence B6–B8).
 *
 * Fail fast: any broken package stops the app; the message names every package and what is wrong with it.
 * Only media/ is public: body.html writes media/<file>, served at /articles/<slug>/media/<file>.
 */
@Repository
public class ArticlePackageRepository {

    public static final String URL_PREFIX = "/articles/";
    public static final String MEDIA = "media/";
    /** An evidence mark in body.html (CONTEXT.md, 證據標記): a citation that points at its evidence. */
    public static final String EVIDENCE_MARK = "sup.cite[data-e]";
    public static final String EVIDENCE_FILE = "evidence.json";

    private static final Pattern FRAME_TAG = Pattern.compile("<\\s*(html|head|style)[\\s>/]", Pattern.CASE_INSENSITIVE);
    private static final Pattern MEDIA_ATTR = Pattern.compile("(\\s(?:src|poster|href)\\s*=\\s*\")media/([^\"#?]*)");

    private static final Logger LOG = LoggerFactory.getLogger(ArticlePackageRepository.class);

    private final Path dir;
    private final ObjectMapper mapper = new ObjectMapper().enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
    private final Map<String, ArticlePackageModel> bySlug = new LinkedHashMap<>();   // newest first
    private final Map<String, ArticleMapModel> maps = new LinkedHashMap<>();         // canvas structure, built once at load (P9)

    public ArticlePackageRepository(@Value("${qilinfish.articles.dir}") String __dir) throws IOException {
        this.dir = Path.of(__dir).toAbsolutePath().normalize();
        loadAll();
    }

    public Path getDir() { return dir; }

    public Optional<ArticlePackageModel> findBySlug(String __slug) { return Optional.ofNullable(bySlug.get(__slug)); }

    /** The package's canvas structure (article-canvas B18), built when the packages loaded (P9); empty for an unknown slug. */
    public Optional<ArticleMapModel> findMap(String __slug) { return Optional.ofNullable(maps.get(__slug)); }

    /** Every package slug, newest first. */
    public List<String> findAllSlugs() { return List.copyOf(bySlug.keySet()); }

    /** Articles in one language that have evidence marks, newest first (the product page's real examples). */
    public List<ArticlePackageModel> findEvidenceMarkedByLang(boolean __en) {
        return findByLang(__en).stream().filter(ArticlePackageModel::isEvidenceMarked).toList();
    }

    /** Articles in one language, newest first. */
    public List<ArticlePackageModel> findByLang(boolean __en) {
        return bySlug.values().stream().filter(a -> a.isEn() == __en).toList();
    }

    /**
     * The /products/content demo (article-evidence B14): the first <p> of the package whose evidence mark points at __eId,
     * as HTML, with its [n] links pointing at the article page's reference list (F7), and the evidence its marks use.
     * Empty when there is no such package or paragraph.
     */
    public Optional<Passage> findPassage(String __slug, String __eId, String __articleUrl) {
        ArticlePackageModel a = bySlug.get(__slug);
        if (a == null) return Optional.empty();
        Document doc = Jsoup.parseBodyFragment(a.getBodyBeforeCta() + a.getBodyAfterCta());
        for (Element p : doc.select("p")) {
            Elements marks = p.select(EVIDENCE_MARK);
            boolean hit = marks.stream().anyMatch(m -> List.of(m.attr("data-e").trim().split("\\s+")).contains(__eId));
            if (!hit) continue;
            endAtLastMark(p, marks.last());
            for (Element link : p.select("sup.cite a[href^=#]")) link.attr("href", __articleUrl + link.attr("href"));
            Map<String, EvidenceModel> used = new LinkedHashMap<>();
            for (Element m : marks) {
                for (String id : m.attr("data-e").trim().split("\\s+")) {
                    EvidenceModel e = a.getEvidence().get(id);
                    if (e != null) used.putIfAbsent(id, e);
                }
            }
            return Optional.of(new Passage(a, p.outerHtml(), List.copyOf(used.values())));
        }
        return Optional.empty();
    }

    /**
     * Option B (prototype): the demo ends with the paragraph's last evidence mark; every node after it (text, links,
     * bold, at any depth inside the paragraph) is removed.
     */
    private static void endAtLastMark(Element __p, Element __last) {
        for (Node n = __last; n != null && n != __p; n = n.parentNode()) {
            while (n.nextSibling() != null) n.nextSibling().remove();
        }
    }

    /** One paragraph of an article package, with the evidence its marks point at. */
    public record Passage(ArticlePackageModel article, String html, List<EvidenceModel> evidence) { }

    /** Public URL of a file inside a package, e.g. media/hero.jpg -> /articles/<slug>/media/hero.jpg; null stays null. */
    public static String mediaUrl(ArticlePackageModel __article, String __file) {
        return __file == null ? null : URL_PREFIX + __article.getSlug() + "/" + __file;
    }

    private void loadAll() throws IOException {
        if (!Files.isDirectory(dir)) {
            throw new IllegalStateException("qilinfish.articles.dir (ARTICLES_DIR) is not a folder: " + dir);
        }
        List<String> problems = new ArrayList<>();
        List<ArticlePackageModel> found = new ArrayList<>();
        try (Stream<Path> children = Files.list(dir)) {
            for (Path pkg : children.filter(Files::isDirectory).sorted().toList()) {
                ArticlePackageModel a = loadOne(pkg, problems);
                if (a != null) found.add(a);
            }
        }
        if (!problems.isEmpty()) {
            throw new IllegalStateException("Broken article packages in " + dir + ":\n  - " + String.join("\n  - ", problems));
        }
        found.sort(Comparator.comparing(ArticlePackageModel::getDate).reversed().thenComparing(ArticlePackageModel::getSlug));
        found.forEach(a -> bySlug.put(a.getSlug(), a));
        for (ArticlePackageModel a : found) {
            ArticleMapModel map = ArticleMapBuilder.build(a);
            // the canvas page still opens; the anomaly names what the structure could not place (spec stop condition)
            map.anomalies().forEach(why -> LOG.warn("Article package {}: canvas structure: {}", a.getSlug(), why));
            maps.put(a.getSlug(), map);
        }
    }

    /** Returns the package, or null after adding what is wrong with it to __problems. */
    private ArticlePackageModel loadOne(Path __pkg, List<String> __problems) throws IOException {
        String name = __pkg.getFileName().toString();
        int before = __problems.size();
        Path json = __pkg.resolve("article.json");
        Path bodyFile = __pkg.resolve("body.html");
        if (!Files.isRegularFile(json)) { __problems.add(name + ": article.json not found"); }
        if (!Files.isRegularFile(bodyFile)) { __problems.add(name + ": body.html not found"); }
        if (__problems.size() > before) return null;

        ArticlePackageModel a;
        try {
            a = mapper.readValue(json.toFile(), ArticlePackageModel.class);
        } catch (UnrecognizedPropertyException e) {
            __problems.add(name + ": article.json has an unknown field '" + e.getPropertyName() + "'");
            return null;
        } catch (JsonProcessingException e) {
            __problems.add(name + ": article.json is not valid: " + e.getOriginalMessage());
            return null;
        }

        check(name.equals(a.getSlug()), __problems, name, "slug in article.json is '" + a.getSlug() + "', must match the folder name");
        check(ArticlePackageModel.ZH.equals(a.getLang()) || ArticlePackageModel.EN.equals(a.getLang()),
            __problems, name, "lang is '" + a.getLang() + "', must be zh or en");
        requireText(a.getTitle(), "title", name, __problems);
        requireText(a.getLede(), "lede", name, __problems);
        requireText(a.getSummary(), "summary", name, __problems);
        if (requireText(a.getDate(), "date", name, __problems)) {
            try {
                LocalDate.parse(a.getDate());
            } catch (DateTimeParseException e) {
                __problems.add(name + ": date '" + a.getDate() + "' must be yyyy-MM-dd");
            }
        }
        if (a.getHero() == null) {
            __problems.add(name + ": hero is missing (hero.image is required)");
        } else {
            if (requireText(a.getHero().getImage(), "hero.image", name, __problems)) {
                requireMedia(__pkg, a.getHero().getImage(), "hero.image", name, __problems);
            }
            if (a.getHero().getVideo() != null) {
                requireMedia(__pkg, a.getHero().getVideo(), "hero.video", name, __problems);
            }
        }
        if (requireText(a.getCover(), "cover", name, __problems)) {
            requireMedia(__pkg, a.getCover(), "cover", name, __problems);
        }

        String body = Files.readString(bodyFile, StandardCharsets.UTF_8);
        Matcher frame = FRAME_TAG.matcher(body);
        Set<String> frameTags = new LinkedHashSet<>();
        while (frame.find()) frameTags.add(frame.group(1).toLowerCase());
        for (String tag : frameTags) {
            __problems.add(name + ": body.html contains <" + tag + ">; it must hold the article content only");
        }
        Matcher media = MEDIA_ATTR.matcher(body);
        while (media.find()) {
            requireMedia(__pkg, MEDIA + media.group(2), "body.html", name, __problems);
        }
        Document doc = Jsoup.parse(body, "", Parser.htmlParser().setTrackPosition(true));
        int ctaAt = findCtaPosition(doc, name, __problems);
        Map<String, EvidenceModel> evidence = loadEvidence(__pkg, doc.select(EVIDENCE_MARK), name, __problems);
        if (__problems.size() > before) return null;

        a.setBodyBeforeCta(pointMediaAtPublicPath(body.substring(0, ctaAt), name));
        a.setBodyAfterCta(pointMediaAtPublicPath(body.substring(ctaAt), name));
        // always set here, so a value in article.json could never count; data-e is what makes a <sup class="cite">
        // an evidence mark (a plain reference number has none)
        a.setEvidenceMarked(!doc.select(EVIDENCE_MARK).isEmpty());
        a.setEvidence(evidence);
        return a;
    }

    /**
     * B6–B8 (D4): an article with evidence marks must have evidence.json, and every E number of every mark must be in it
     * with a quote, qualifiers and a URL. Returns the evidence the marks use, in file order (empty with no marks: then the
     * file is not read at all). Problems name the package and every E number that fails.
     */
    private Map<String, EvidenceModel> loadEvidence(Path __pkg, Elements __marks, String __name, List<String> __problems) {
        if (__marks.isEmpty()) return Map.of();
        Set<String> used = new LinkedHashSet<>();
        for (Element mark : __marks) {
            for (String id : mark.attr("data-e").trim().split("\\s+")) if (!id.isEmpty()) used.add(id);
        }
        Path file = __pkg.resolve(EVIDENCE_FILE);
        if (!Files.isRegularFile(file)) {
            __problems.add(__name + ": body.html has evidence marks but " + EVIDENCE_FILE + " not found");
            return Map.of();
        }
        EvidenceModel.File parsed;
        try {
            parsed = mapper.readValue(file.toFile(), EvidenceModel.File.class);
        } catch (UnrecognizedPropertyException e) {
            __problems.add(__name + ": " + EVIDENCE_FILE + " has an unknown field '" + e.getPropertyName() + "'");
            return Map.of();
        } catch (IOException e) {
            __problems.add(__name + ": " + EVIDENCE_FILE + " is not valid: " + e.getMessage());
            return Map.of();
        }
        Map<String, EvidenceModel> byId = new LinkedHashMap<>();
        if (parsed.getEvidence() != null) {
            for (EvidenceModel e : parsed.getEvidence()) if (e != null && e.getId() != null) byId.putIfAbsent(e.getId(), e);
        }
        List<String> notFound = new ArrayList<>();
        Map<String, List<String>> incomplete = new LinkedHashMap<>();
        for (String id : used) {
            EvidenceModel e = byId.get(id);
            if (e == null) { notFound.add(id); continue; }
            List<String> missing = new ArrayList<>();
            if (e.getQuote() == null || e.getQuote().stream().noneMatch(l -> l != null && l.getText() != null && !l.getText().isBlank())) {
                missing.add("quote");
            }
            // sentence-markers D9: evidence with sentence ids on its quote lines has no qualifiers
            if (!e.hasSentenceIds() && !e.hasQualifiers()) missing.add("qualifiers");
            if (!e.hasUrl()) missing.add("url");
            if (e.getFailures() != null) {
                // source-excerpts D23: a failure names a link of the URL field, or the panel could not show it
                List<String> links = e.getUrlParts().stream().filter(EvidenceModel.UrlPart::link).map(EvidenceModel.UrlPart::text).toList();
                e.getFailures().keySet().forEach(u -> { if (!links.contains(u)) missing.add("URL " + u + " for its failure"); });
            }
            if (!missing.isEmpty()) incomplete.put(id, missing);
        }
        if (!notFound.isEmpty()) {
            __problems.add(__name + ": evidence marks point at " + String.join(", ", notFound) + ", not in " + EVIDENCE_FILE);
        }
        incomplete.forEach((id, missing) ->
            __problems.add(__name + ": evidence " + id + " in " + EVIDENCE_FILE + " has no " + String.join(", no ", missing)));
        Map<String, EvidenceModel> out = new LinkedHashMap<>();
        byId.forEach((id, e) -> { if (used.contains(id)) out.put(id, e); });
        return out;
    }

    /**
     * SP16: the article asks its question in its own box, .bl-invite, and the site adds the survey button at the end of it.
     * So there must be exactly one box, with no link of its own. Same rule as CompanyofOne's export.
     * Returns where the box's end tag starts in the original body.html (the markup itself is never re-serialised), or -1.
     */
    private static int findCtaPosition(Document __doc, String __name, List<String> __problems) {
        Elements invites = __doc.select(".bl-invite");
        if (invites.size() != 1) {
            __problems.add(__name + ": body.html must have exactly one .bl-invite box, found " + invites.size()
                + " (the site adds the survey button to it)");
            return -1;
        }
        Element invite = invites.first();
        if (!invite.select("a").isEmpty()) {
            __problems.add(__name + ": the .bl-invite box in body.html must not contain links (the site adds the survey button)");
            return -1;
        }
        Range end = invite.endSourceRange();
        if (!end.isTracked()) {
            __problems.add(__name + ": the .bl-invite box in body.html has no end tag");
            return -1;
        }
        return end.start().pos();
    }

    /** media/<file> in src, poster and href becomes /articles/<slug>/media/<file>, the only public part of a package. */
    private static String pointMediaAtPublicPath(String __html, String __name) {
        return MEDIA_ATTR.matcher(__html).replaceAll(m ->
            Matcher.quoteReplacement(m.group(1) + URL_PREFIX + __name + "/" + MEDIA + m.group(2)));
    }

    private static boolean requireText(String __value, String __field, String __name, List<String> __problems) {
        boolean ok = __value != null && !__value.isBlank();
        check(ok, __problems, __name, __field + " is missing");
        return ok;
    }

    /** A referenced file must be a real file inside the package's media/ folder, the only public part. */
    private static void requireMedia(Path __pkg, String __file, String __field, String __name, List<String> __problems) {
        Path mediaDir = __pkg.resolve("media").normalize();
        Path target = __pkg.resolve(__file).normalize();
        if (!__file.startsWith(MEDIA) || !target.startsWith(mediaDir)) {
            __problems.add(__name + ": " + __field + " '" + __file + "' must be a file under media/");
        } else if (!Files.isRegularFile(target)) {
            __problems.add(__name + ": " + __field + " '" + __file + "' not found");
        }
    }

    private static void check(boolean __ok, List<String> __problems, String __name, String __why) {
        if (!__ok) __problems.add(__name + ": " + __why);
    }
}
