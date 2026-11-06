package com.qilinfish.website.repository;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.qilinfish.website.model.ArticleMapModel;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * article-canvas B19 on the four real article packages (content/articles, the site's own copy).
 * Every expected count is read straight from body.html and evidence.json with jsoup, not from ArticleMapBuilder.
 */
class ArticleMapRealContentTest {

    static final Path CONTENT = Path.of("../content/articles");
    static ArticlePackageRepository repo;

    @BeforeAll
    static void load() throws Exception {
        repo = new ArticlePackageRepository(CONTENT.toString());
    }

    @ParameterizedTest
    @ValueSource(strings = {"solo-trust", "ai-handover", "shadow-ai", "shadow-ai-en"})
    void structureMatchesTheArticlePackage(String __slug) throws Exception {
        ArticleMapModel map = repo.findMap(__slug).orElseThrow();
        Path pkg = CONTENT.resolve(__slug);
        Document body = Jsoup.parseBodyFragment(Files.readString(pkg.resolve("body.html"), StandardCharsets.UTF_8));
        List<Element> h2s = body.select("h2").stream().filter(h -> !h.id().equals("refs")).toList();
        List<Element> marks = body.select("sup.cite[data-e]");
        Set<String> evidenceIds = new HashSet<>();
        Path ev = pkg.resolve("evidence.json");
        if (Files.exists(ev)) {
            for (JsonNode e : new ObjectMapper().readTree(ev.toFile()).get("evidence")) evidenceIds.add(e.get("id").asText());
        }

        // B19: topic circles = body H2s (the references are not one, P2), in order, named by the H2 id
        assertThat(map.circles()).extracting(ArticleMapModel.Circle::id).containsExactlyElementsOf(h2s.stream().map(Element::id).toList());
        // B19: fact points = evidence marks
        assertThat(map.facts()).hasSize(marks.size());
        // B19: every E number of every fact point is in evidence.json
        assertThat(map.facts()).allSatisfy(f -> assertThat(evidenceIds).containsAll(f.ids()));
        // B19: path steps = circles + fact points, the preface's fact points included
        assertThat(map.path()).hasSize(map.circles().size() + map.facts().size());
        assertThat(map.path()).extracting(ArticleMapModel.Step::n).containsExactlyElementsOf(range(map.path().size()));

        // the preface's fact points are the marks before the first H2, and they lead the path (D18)
        int beforeFirstH2 = h2s.isEmpty() ? marks.size() : (int) marks.stream().filter(m -> precedes(m, h2s.get(0))).count();
        assertThat(map.prefaceFactCount()).isEqualTo(beforeFirstH2);
        assertThat(map.path().subList(0, beforeFirstH2)).allSatisfy(s -> assertThat(s.isCircle()).isFalse());
        // spec stop condition: no mark the structure cannot place
        assertThat(map.anomalies()).isEmpty();

        // B17: one card per E number used, each linking back to every fact point that cites it
        Set<String> used = new HashSet<>();
        marks.forEach(m -> used.addAll(List.of(m.attr("data-e").trim().split("\\s+"))));
        assertThat(map.cards()).extracting(ArticleMapModel.Card::id).doesNotHaveDuplicates().containsExactlyInAnyOrderElementsOf(used);
        int links = marks.stream().mapToInt(m -> m.attr("data-e").trim().split("\\s+").length).sum();
        assertThat(map.cards().stream().mapToInt(c -> c.citedBy().size()).sum()).isEqualTo(links);
    }

    private static boolean precedes(Element __a, Element __b) {
        Element all = __a.ownerDocument().body();
        List<Element> order = all.getAllElements();
        return order.indexOf(__a) < order.indexOf(__b);
    }

    private static List<Integer> range(int __n) {
        List<Integer> out = new ArrayList<>();
        for (int i = 1; i <= __n; i++) out.add(i);
        return out;
    }
}
