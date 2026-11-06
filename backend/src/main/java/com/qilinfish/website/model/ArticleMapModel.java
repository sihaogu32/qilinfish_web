package com.qilinfish.website.model;

import java.util.ArrayList;
import java.util.List;

/**
 * Pure data Model — the structure of one article package for its canvas page (article-canvas B18, CONTEXT.md 畫布版):
 * layer 0 (title, lede and every element before the first H2) → topic circles (body H2s; the references are not one, P2)
 * → sub-circles (H3) → blocks (top-level elements of body.html, as HTML) → fact points (one per evidence mark).
 * Built once per package when the packages load (P9), by ArticleMapBuilder.
 *
 * The block HTML is ready to show: every evidence mark carries id="fact-<n>", data-fact and data-step, and is followed
 * by links to its evidence cards (B17). Numbers: fact points 1..n in reading order; path steps 1..m (B11, D18):
 * the preface's fact points first, then each circle followed by its own fact points.
 */
public record ArticleMapModel(String slug, List<Block> preface, List<Circle> circles, List<Block> refs,
                              List<Fact> facts, List<Card> cards, List<String> anomalies) {

    /** A topic circle: one body H2. id is the H2's id, so the linear page and the canvas page name it alike (B4). */
    public record Circle(String id, String title, String eyebrow, int step, List<Block> blocks, List<Sub> subs) {
        public int factCount() {
            return blocks.stream().mapToInt(Block::factCount).sum() + subs.stream().mapToInt(Sub::factCount).sum();
        }
    }

    /** A sub-circle: one H3 under a circle. body.html gives H3s no id; this one is {circle id}-s{n}. */
    public record Sub(String id, String title, List<Block> blocks) {
        public int factCount() { return blocks.stream().mapToInt(Block::factCount).sum(); }
    }

    /**
     * One top-level element of body.html as HTML. The .bl-invite box is cut where the site puts the survey button:
     * html ends there and htmlAfterCta (null in every other block) holds the rest.
     */
    public record Block(String html, String htmlAfterCta, int factCount) {
        public boolean hasCta() { return htmlAfterCta != null; }
    }

    /** One fact point: evidence mark number n (1-based, reading order), its path step, its E numbers, its circle (null = layer 0). */
    public record Fact(int n, int step, List<String> ids, String circleId) { }

    /** One evidence card at the foot of the page, once per E number (B17, P10), with the fact points that cite it. */
    public record Card(String id, EvidenceModel evidence, List<Integer> citedBy) { }

    /** One step of the reading path (B11, D18): a circle (circleId set, fact 0) or a fact point. */
    public record Step(int n, String circleId, int fact) {
        public boolean isCircle() { return fact == 0; }
    }

    /** Reading path: the preface's fact points, then each circle and its fact points (B19: circles + fact points). */
    public List<Step> path() {
        List<Step> out = new ArrayList<>();
        for (Fact f : facts) {
            if (f.circleId() != null) continue;
            out.add(new Step(f.step(), null, f.n()));
        }
        for (Circle c : circles) {
            out.add(new Step(c.step(), c.id(), 0));
            for (Fact f : facts) if (c.id().equals(f.circleId())) out.add(new Step(f.step(), c.id(), f.n()));
        }
        return out;
    }

    public int prefaceFactCount() { return preface.stream().mapToInt(Block::factCount).sum(); }

    public boolean hasFacts() { return !facts.isEmpty(); }
}
