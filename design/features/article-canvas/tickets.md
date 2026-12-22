# article-canvas 票單

狀態：AC1–AC6 已完成（2026-11-06 驗收，提交 qilinfish_web 8a31f3e、f83cdf9、e928da1、a1b5fd4、5e471b2、0384d2d；CompanyofOne 45acff9）。整合驗證與各票證據在 CompanyofOne `.scratch/tickets/AC1…AC6`、`INT`；驗收頁 https://claude.ai/artifact/Uj2tNdJ1mSL5qRU39agFkF 。規格：`spec.md`（同目錄）。實作中的疑慮由使用者授權 Fable 決斷（2026-11-06），Fable 無法決斷的才問使用者；Fable 的決斷編號 F1、F2…，寫在 `spec.md`「Fable 決斷」一節。

| 票單 | 行為 | 規格 | 相依 | repo | 狀態 |
|---|---|---|---|---|---|
| AC1 | 伺服器算結構，`/map` 回無 JS 的巢狀大綱頁 | B1、B2、B17、B18、B19、P2、P8、P9、P10、F1–F4 | — | qilinfish_web | 已完成（2026-11-06 驗收，提交 qilinfish_web 8a31f3e） |
| AC2 | 桌機三層縮放與證據卡 | B6–B9、B14、D15、P1、P3、P4、P7、P11 | AC1 | qilinfish_web | 已完成（2026-11-06 驗收，提交 qilinfish_web f83cdf9） |
| AC3 | 切換鈕、切換帶位置、零事實點不顯示鈕 | B3、B4、B5、B20、F5、F6 | AC1 | qilinfish_web | 已完成（2026-11-06 驗收，提交 qilinfish_web 5e471b2，含五票整合） |
| AC4 | 導覽路徑與看過記號 | B10–B13、D18 | AC2 | qilinfish_web | 已完成（2026-11-06 驗收，提交 qilinfish_web e928da1） |
| AC5 | 手機版面 | B15、B16 | AC4 | qilinfish_web | 已完成（2026-11-06 驗收，提交 qilinfish_web a1b5fd4） |
| AC6 | 術語、指路、追蹤 | D6、D12 | — | 兩邊 | 已完成（2026-11-06 驗收，提交 qilinfish_web 0384d2d、CompanyofOne 45acff9） |

相依順序：AC1 與 AC6 可同時做；AC2、AC3 在 AC1 之後；AC4 在 AC2 之後；AC5 在 AC4 之後。

每張票做完、測試全綠時，存一份快照到 CompanyofOne `.scratch/tickets/<票單名>/`（patch 與證據）。驗收前不提交。

## AC1　伺服器結構與無 JS 大綱頁

- 範圍：`BlogController` 加 `/blog/{slug}/map`（英文走 `/en` 前綴）；新檔 `ArticleMapBuilder`、`ArticleMapModel`；模板 `templates/blog/map.html`，沒有 `<script>` 也可讀：主題 → 子主題 → 段落 → 事實點，事實點後接 E 編號連結，證據卡集中頁尾各一次並連回事實點（B17）；canonical（B2）、hreflang（P8）；解析結果隨彙整資訊包載入快取（P9）；證據卡有 E 編號（P10）。`h2#refs` 不當主題圈（P2）。slug 不存在或語言不符 404（B1）。
- 測試：`ArticleMapRealContentTest` 對四篇斷言 B19 四條；`BlogControllerTest` 加路由、404、canonical、hreflang。
- 不在範圍：畫布 JS、切換鈕、樣式檔。
- 驗收步驟：`mvn test`；啟動 app，對四篇打 `/map`，看狀態碼、head、頁面；關 JS 開 solo-trust `/map`。
- 預期證據：測試輸出；四篇 `/map` 的狀態碼與 head 摘要；solo-trust 關 JS 的截圖（頁首、一個事實點與 E 編號連結、頁尾證據卡）。
- 停止條件：某篇標記落在 H2 之外且不在前言。

## AC2　桌機三層縮放與證據卡

- 範圍：新檔 `static/css/canvas.css`、`static/js/canvas.js`；`map.html` 加上畫布用的 data 屬性與載入點。層 0 圈與路徑線、hero 底圖（B6、P3、P4）；層 1 完整段落、H3 子圈、圖表（B7）；層 2 整個區塊＋反白＋證據卡（B8、D15、P11）；退一層、回層 0（B9）；縮放動畫，無第三方套件（B14）；導覽列不蓋內容（P7）。不動 `qilinfish.css`（P1）。
- 不在範圍：路徑、記號、手機規則、切換鈕。
- 驗收步驟：無頭 Chrome 1440×900 開兩篇 `/map`，進層 1、層 2；量超出與幀時間。
- 預期證據：solo-trust 與 ai-handover 的層 0、1、2 截圖；層 1、層 2 超出檢查數字；幀時間。
- 停止條件：需要改 `qilinfish.css` 才能排得下。

## AC3　切換鈕與帶位置

- 範圍：`article.html` 與 `map.html` 頂端同一個切換鈕（中文「逐段閱讀」「全貌閱讀」，英文 "Read in order" "See the whole"，B3）；線性版帶目前 H2 的 id 到 `/map#<id>`，畫布版帶目前主題圈到 `/blog/{slug}#<id>`（B4）；事實點為 0 的彙整資訊線性版不顯示鈕（B20）；不記住選擇（B5）。
- 不在範圍：畫布本身。
- 驗收步驟：線性版捲到第三個 H2 按切換；畫布層 1 按切換；開零事實點彙整資訊的線性版（驗收時是 shadow-ai；2026-11-06 shadow-ai 補標記後改為測試彙整資訊包 `test-zh-video`）。
- 預期證據：兩個方向切換的前後截圖；零事實點彙整資訊線性版沒有鈕、`/map` 仍 200（`BlogControllerTest` 的 `test-zh-video` 案例）。
- 停止條件：某篇 H2 沒有 id。

## AC4　導覽路徑與看過記號

- 範圍：`canvas.js`：路徑（前言事實點 → 圈 → 事實點 … → 回層 0）、位置記最後看過的事實點、←／→、上一步／下一步鈕（B11–B13、D18）；看過記號存 localStorage 依 slug，層 0 與層 1 的記號樣式（B10）。
- 不在範圍：手機滑動。
- 驗收步驟：從層 0 按 → 走到圈 1 第 1 個事實點；退回再前進；重新載入。
- 預期證據：連續截圖；退回再前進的狀態紀錄；重新載入後記號仍在的截圖；路徑步數＝圈數＋事實點數（兩篇）。

## AC5　手機版面

- 範圍：`canvas.css`、`canvas.js` 的 390px 規則：層 0 直向路徑、點擊進出、層 1 與層 2 滿版、左右滑走路徑（B15、B16）。
- 驗收步驟：無頭 Chrome 390×844 開兩篇，進三層，滑動四次，量超出。
- 預期證據：兩篇在 390 寬的層 0、1、2 整頁截圖；超出檢查 0；滑動四次的狀態紀錄。
- 停止條件：圖、表或卡超出且不能左右滑。

## AC6　術語、指路、追蹤

- 範圍：`qilinfish_web/CONTEXT.md` 加六個詞條（線性版、畫布版、主題圈、事實點、層 0／1／2、結構圖，D6）；`CompanyofOne/CONTEXT.md` 加「畫布版：見網站 repo」；`CompanyofOne/docs/tracking.md` 加兩筆：結構圖（第二期）、產品頁示範改用畫布，日期 2026-11-06（D12）。這三個檔案是決策文件，票單核准即視為核准這些改動。
- 預期證據：三個檔案的 diff。
