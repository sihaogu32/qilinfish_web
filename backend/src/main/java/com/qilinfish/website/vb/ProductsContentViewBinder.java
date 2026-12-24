package com.qilinfish.website.vb;

import com.qilinfish.website.model.LandingDemoModel;

/**
 * ViewBinder for the Trunifact product page (/products/content) — the "VM" in MVVM.
 * Five parts in order (landing-page B1): 1 Learning zone (the first screen), 2 Data zone,
 * 3 where the source text comes from, 4 before you start, 5 plans. Parts 1 and 2 each have a clickable demo
 * (resources/landing/*.json, read at start-up by LandingDemoRepository); the plan table's rows and columns are model
 * attributes set by ProductsController. Fixed copy comes from i18n/products_content*.properties (pc. keys).
 */
public class ProductsContentViewBinder {

    private LandingDemoModel learning;   // part 1
    private LandingDemoModel data;       // part 2

    public ProductsContentViewBinder() { }

    public LandingDemoModel getLearning() { return learning; }
    public void setLearning(LandingDemoModel __demo) { this.learning = __demo; }

    public LandingDemoModel getData() { return data; }
    public void setData(LandingDemoModel __demo) { this.data = __demo; }
}
