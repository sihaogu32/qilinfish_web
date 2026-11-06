package com.qilinfish.website.repository;

import com.qilinfish.website.model.ArticleMapModel;
import com.qilinfish.website.model.ArticleMapModel.Block;
import com.qilinfish.website.model.ArticleMapModel.Card;
import com.qilinfish.website.model.ArticleMapModel.Circle;
import com.qilinfish.website.model.ArticleMapModel.Fact;
import com.qilinfish.website.model.ArticleMapModel.Sub;
import com.qilinfish.website.model.ArticlePackageModel;
import com.qilinfish.website.model.EvidenceModel;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Builds an article package's canvas structure (ArticleMapModel) from its body.html and evidence.json (article-canvas B18).
 * Walks the children of the element that holds the H2s:
 * every element before the first H2 is layer 0; a body H2 opens a topic circle; h2#refs opens the references (P2);
 * an H3 opens a sub-circle; a div.qf-eyebrow right before an H2 is that circle's number.
 * The page reads without JavaScript (B17), so data-reveal is dropped and data-sv-grow charts are shown grown.
 *
 * Anomalies (the spec's stop condition: a mark the structure cannot place) are listed, never thrown: an evidence mark in
 * a heading or in the references, an H2 that is not beside the others, an H2 without id, a mark outside the walked elements.
 */
public final class ArticleMapBuilder {

    public static final String REFS_ID = "refs";
    /** Where the site puts the survey button (the end of the .bl-invite box); cut out again per block. */
    private static final String CTA = "<!--cv-cta-->";
    /** The block a fact point shows at layer 2 (B8): the innermost of these around its mark. */
    private static final String UNIT = "p, li, tr, figcaption, blockquote, dd, dt, .sv-src";

    private ArticleMapBuilder() { }

    public static ArticleMapModel build(ArticlePackageModel __a) {
        Document doc = Jsoup.parseBodyFragment(__a.getBodyBeforeCta() + CTA + __a.getBodyAfterCta());
        doc.outputSettings().prettyPrint(false);
        doc.select("[data-reveal]").removeAttr("data-reveal");
        doc.select("[data-sv-grow]").addClass("is-grown");
        int allMarks = doc.select(ArticlePackageRepository.EVIDENCE_MARK).size();
        Walk w = new Walk(__a);

        Element first = doc.selectFirst("h2");
        Element root = first == null ? soleChildDown(doc.body()) : first.parent();
        for (Element h2 : doc.select("h2")) {
            if (h2.parent() != root) w.anomalies.add("H2 not beside the others: " + h2.text());
            if (h2.id().isEmpty()) w.anomalies.add("H2 without id: " + h2.text());
        }

        List<Block> preface = new ArrayList<>();
        List<Circle> circles = new ArrayList<>();
        List<Block> refs = new ArrayList<>();
        List<Block> into = preface;
        List<Sub> subs = null;
        String circleId = null;
        String eyebrow = null;
        boolean inRefs = false;
        for (Element el : root.children()) {
            if (el.is("div.qf-eyebrow") && el.nextElementSibling() != null && el.nextElementSibling().is("h2")) {
                eyebrow = el.text();
                continue;
            }
            if (el.is("h2")) {
                w.noMarkIn(el, "H2");
                if (REFS_ID.equals(el.id())) {
                    inRefs = true;
                    into = refs;
                    refs.add(new Block(el.outerHtml(), null, 0));
                    continue;
                }
                if (inRefs) w.anomalies.add("H2 after the references: " + el.text());
                circleId = el.id();
                into = new ArrayList<>();
                subs = new ArrayList<>();
                circles.add(new Circle(circleId, el.text(), eyebrow, ++w.step, into, subs));
                eyebrow = null;
                continue;
            }
            if (el.is("h3") && subs != null && !inRefs) {
                w.noMarkIn(el, "H3");
                into = new ArrayList<>();
                subs.add(new Sub(circleId + "-s" + (subs.size() + 1), el.text(), into));
                continue;
            }
            if (inRefs) {
                w.noMarkIn(el, "the references");
                into.add(Walk.cut(el.addClass("cv-block").outerHtml(), 0));
            } else {
                into.add(w.block(el, circleId));
            }
        }
        if (w.facts.size() != allMarks) {
            w.anomalies.add("evidence marks outside the walked elements: " + (allMarks - w.facts.size()));
        }
        return new ArticleMapModel(__a.getSlug(), List.copyOf(preface), List.copyOf(circles), List.copyOf(refs),
            List.copyOf(w.facts), w.cards(), List.copyOf(w.anomalies));
    }

    /** With no H2 at all: the innermost element that holds everything (body, its only child, and so on). */
    private static Element soleChildDown(Element __el) {
        Element e = __el;
        while (e.childrenSize() == 1 && e.child(0).childrenSize() > 0) e = e.child(0);
        return e;
    }

    /** Numbering state of one walk through the body, in reading order. */
    private static final class Walk {
        final ArticlePackageModel article;
        final List<Fact> facts = new ArrayList<>();
        final Map<String, List<Integer>> citedBy = new LinkedHashMap<>();
        final List<String> anomalies = new ArrayList<>();
        int step;

        Walk(ArticlePackageModel __a) { this.article = __a; }

        /**
         * One block of a circle or of layer 0: each evidence mark becomes a fact point (id, data-fact, data-step) followed
         * by a link to each of its evidence cards; the element around it (paragraph, list item, table row …) gets data-cv-unit.
         */
        Block block(Element __el, String __circleId) {
            int count = 0;
            for (Element mark : __el.select(ArticlePackageRepository.EVIDENCE_MARK)) {
                int n = facts.size() + 1;
                List<String> ids = List.of(mark.attr("data-e").trim().split("\\s+"));
                facts.add(new Fact(n, ++step, ids, __circleId));
                count++;
                mark.attr("id", "fact-" + n).attr("data-fact", String.valueOf(n)).attr("data-step", String.valueOf(step));
                Element unit = mark.parent() == null ? null : mark.parent().closest(UNIT);
                (unit != null ? unit : __el).attr("data-cv-unit", "");
                Element links = new Element("span").addClass("cv-elinks");
                for (String id : ids) {
                    if (!article.getEvidence().containsKey(id)) anomalies.add("fact " + n + ": " + id + " not in evidence.json");
                    citedBy.computeIfAbsent(id, k -> new ArrayList<>()).add(n);
                    if (links.childrenSize() > 0) links.appendText(" ");
                    links.appendElement("a").addClass("cv-elink").attr("href", "#ev-" + id).text(id);
                }
                mark.after(links);
            }
            __el.addClass("cv-block");
            return cut(__el.outerHtml(), count);
        }

        /** Cuts a block at the survey button's place (only the .bl-invite box holds it). */
        static Block cut(String __html, int __facts) {
            int at = __html.indexOf(CTA);
            if (at < 0) return new Block(__html, null, __facts);
            return new Block(__html.substring(0, at), __html.substring(at + CTA.length()), __facts);
        }

        void noMarkIn(Element __el, String __where) {
            if (!__el.select(ArticlePackageRepository.EVIDENCE_MARK).isEmpty()) {
                anomalies.add("evidence mark in " + __where + ": " + __el.text());
            }
        }

        /** One card per E number, in E-number order (E2 before E10), each with the fact points citing it. */
        List<Card> cards() {
            Map<String, List<Integer>> sorted = new TreeMap<>(Comparator.comparingInt(Walk::number).thenComparing(s -> s));
            sorted.putAll(citedBy);
            List<Card> out = new ArrayList<>();
            sorted.forEach((id, by) -> {
                EvidenceModel e = article.getEvidence().get(id);
                if (e != null) out.add(new Card(id, e, List.copyOf(by)));
            });
            return List.copyOf(out);
        }

        private static int number(String __id) {
            String digits = __id.replaceAll("\\D", "");
            return digits.isEmpty() ? Integer.MAX_VALUE : Integer.parseInt(digits);
        }
    }
}
