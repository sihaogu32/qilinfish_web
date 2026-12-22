# 彙整資訊閱讀版面同步（reading-layout-sync）票單

- 規格：`design/features/reading-layout-sync/spec.md`（行為 B1–B11、決定 D1–D7、決斷 F1–F3、驗收 V1–V9）
- 狀態：已完成（2026-12-14 驗收，提交 dcbca71；CompanyofOne eada864、46a1e67）。V1–V9 通過，官網測試 114 項全過，CompanyofOne 測試 1473 項（1464 過、0 失敗、9 略過）。
- 快照：每張做完就存一份到 CompanyofOne 的 `.scratch/tickets/<票單>/`（改過的檔案和證據 log）

| 票單 | 一個可觀察的行為 | 行為 | 驗收 | 相依 | 狀態 |
|---|---|---|---|---|---|
| RL1 | 官網彙整資訊頁是新的閱讀版面，兩個 repo 的 CSS 和 JS 逐字相同 | B1–B10 | V1–V9 | 無 | 已完成（2026-12-14 驗收，提交 dcbca71；CompanyofOne eada864） |
| RL2 | 追蹤文件反映同步已經完成 | B11 | 讀 TR130 那一列 | RL1 | 已完成（2026-12-14 驗收，提交 CompanyofOne 46a1e67） |

## RL1 官網彙整資訊頁是新的閱讀版面，兩個 repo 的 CSS 和 JS 逐字相同

狀態：已完成（2026-12-14 驗收，提交 dcbca71；CompanyofOne eada864）

**範圍**

- 動工前量基準：兩個 repo 的 `git status`、`git log -1`；四份檔案的行數和換行方式；官網測試和 CompanyofOne 測試的總數與結果；非彙整資訊 7 種頁面的截圖（V7 的比對基準）。
- CompanyofOne `content/assets/css/qilinfish.css`：加 4 行（F1）。每一行尾端另有一段英文註解，以最終檔的位元組為準。
  - 第 1441 行：`.qf-page:has(> article.bl-post) .ab-hero:has(.ab-hero__video) { padding-top: 64px; }`（D4）
  - 第 1448 行（F2 更正，原本寫 1447）：`.qf-page:has(> article.bl-post) .ab-hero .qf-eyebrow { flex-wrap: wrap; row-gap: 4px; }`（D3）
  - 第 1545–1546 行：`article.bl-post .bl-refs { grid-template-columns: minmax(0, 1fr); }` 和 `article.bl-post .bl-refs a::after { white-space: nowrap; overflow: hidden; text-overflow: ellipsis; overflow-wrap: normal; }`（D2）
- `qilinfish_web` `backend/src/main/resources/static/css/qilinfish.css`：換成和 CompanyofOne 相同的位元組（對現有檔是只加 195 行，不刪）。
- `qilinfish_web` `backend/src/main/resources/static/js/qilinfish.js`：換成 CompanyofOne `content/assets/js/qilinfish.js` 的位元組。
- `qilinfish_web` 範本的版本字串（B9）：`templates/fragments/layout.html`（CSS）、`templates/blog/article.html`、`templates/blog/map.html`（JS），都改成 `20261214-reading`。
- `qilinfish_web` `backend/src/test/java/com/qilinfish/website/controller/BlogControllerTest.java`：2 個斷言裡的 `20261106-canvas` 改成 `20261214-reading`。

**驗收步驟與預期證據**

1. V1：`cmp <CompanyofOne css> <官網 css>`、`cmp <CompanyofOne js> <官網 js>`，都沒有輸出。
2. V2：兩份 CSS 各跑 `tr -d '\r' < 檔 | sha256sum` 和 `| wc -l`，都是 `0fd9507c…cea2cec`、1613。
3. V3：官網 `backend` 全部測試，114 項全過；附 log。
4. V4：CompanyofOne `app` 全部測試，1464 過、0 失敗、9 略過；附 log。
5. V5：本機起官網（自己的 port，`MAIL_ENABLED=false`），彙整資訊頁 4 篇 × 寬 1440 和 390 的整頁截圖。
6. V6：重疊掃描和段內斷字的結果檔，全部是 0。
7. V7：非彙整資訊 7 種頁面動工前後的像素比對結果。
8. V8：`curl` 彙整資訊頁和畫布版，原始碼裡的 CSS、JS 網址。
9. V9：點證據標記、按 Esc 的結果；模擬「減少動態效果」時 `[data-reveal]` 的 opacity。

**停止條件**：動工時要改的檔案有新的提交或未提交的改動；最終 CSS 的雜湊和 V2 不同；要改 Trunifact app 的程式或其他範本才會過。

## RL2 追蹤文件反映同步已經完成

狀態：已完成（2026-12-14 驗收，提交 CompanyofOne 46a1e67）

**範圍**

- CompanyofOne `docs/tracking.md` 的 TR130：改成已結案，寫明由 `qilinfish_web` 的 `design/features/reading-layout-sync/` 處理、驗收日期和提交。只動 TR130 這一列。

**驗收步驟與預期證據**

1. 讀 TR130 那一列，內容和 RL1 的實際結果一致。
2. `git diff docs/tracking.md`：除了使用者原本還沒提交的 TR170 那一列，只有 TR130 這一列改變。

**停止條件**：`docs/tracking.md` 的 TR130 那一列在動工時已經被改過。
