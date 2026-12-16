package com.qilinfish.website.model;

import java.util.List;

/**
 * Pure data Model — one clickable demo on the product page /products/content (landing-page B3–B7), read from
 * resources/landing/&lt;learning|data|brainstorm&gt;-&lt;zh|en&gt;.json (F1). The texts are the approved copy, word for word.
 *
 * @param compare true: every panel always shows and the chosen row's panel is highlighted (the Data zone, B6);
 *                false: only the chosen row's panel shows
 * @param title   the line above the rows
 * @param sub     an optional second line (the topic)
 * @param notes   optional lines above the panels; shown in compare mode only (B6: 「兩個以上的檔都寫到，請對照」)
 * @param rows    the rows, in order; the first is chosen when the page opens
 * @param stats   optional numbers under the demo (B7)
 */
public record LandingDemoModel(boolean compare, String title, String sub, List<String> notes, List<Row> rows, List<Stat> stats) {

    /** One clickable row; lead is shown in bold before the label, tag is the evidence number, if any. */
    public record Row(String id, String lead, String label, String tag, List<Block> blocks) { }

    /** One part of a row's panel: a small label, a sentence (HTML, may hold &lt;mark&gt;), a source line and its link; each optional. */
    public record Block(String kicker, String quote, String source, String url, String host) { }

    /** One number under the demo: "3" "個問題". */
    public record Stat(String n, String t) { }
}
