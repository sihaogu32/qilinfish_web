# 共用樣式和程式的清理・官網側（shared-assets-cleanup）規格

- 狀態：已完成（2026-12-22 驗收，提交 a147aca、7ee0526、fc5e13e）。2026-12-21 使用者核准規格和路徑，同日指示啟動隊友完成
- 票單：`design/features/shared-assets-cleanup/tickets.md`
- 同一輪的另一份在 `CompanyofOne`：`design/features/shared-assets-cleanup/`（產品側；完整的決策清單 D1–D2、F1–F4 在那裡）
- 來源：`docs/tracking.md` TR180；兩個原型（2026-12-21，對現況重新盤點）

## 目標

`qilinfish.css`、`qilinfish.js` 只留有頁面在用的東西。官網的頁面、彙整資訊和部落格的地圖頁的畫面和行為都不變。

## 行為

1. 官網的每一種頁（中、英）、4 份彙整資訊和部落格的地圖頁，清理前後逐元素的計算樣式相同，捲完之後的 DOM 相同，沒有新的 console 錯誤。
2. 這個 repo 的 `qilinfish.css`、`qilinfish.js` 和 `CompanyofOne` 的 `content/assets/` 兩份逐字相同（`cmp` 通過）。
3. `backend/src/main/resources/static/media/` 沒有 `bp_*` 檔。
4. `docs/tracking.md` 沒有 TR180。

## 不做

提問框的文字（trunifact-only D5 是現行行為）、VPS 的 `survey.db`（TR164）、部署到 VPS。

## 決策（完整清單在 `CompanyofOne` 那一份）

| 編號 | 內容 | 由誰決定 | 日期 |
|---|---|---|---|
| D1 | `qilinfish.css` 量到沒人用的全部清（1629 → 1081 行），不只清 TR180 列的 | 使用者 | 2026-12-21 |
| F1 | `qilinfish.js` 清掉問卷程式（1016 → 449 行）；`bp_chain`、`bp_desk`、`bp_mainframe` 的 jpg 和 mp4 共 6 個檔刪掉 | Fable 從 TR180 推得，使用者核准 | 2026-12-21 |
| F2 | 提問框的文字不清；`survey.db` 不在這一輪 | Fable 從現況推得，使用者核准 | 2026-12-21 |
| F3 | 兩個 repo 的複本逐字相同 | Fable 從 TR4 推得，使用者核准 | 2026-12-21 |
| F4 | TR180 刪掉 | Fable 從 D1、F1、F2 推得，使用者核准 | 2026-12-21 |

## 實作細節（採預設）

- `.qf-field[hidden]` 留著。
- 樣式檔裡和內容不符的註解改成照現況。
- `ArticlePackageRepository.java` 裡「same rule as CompanyofOne's export」的註解改成照現況（只改註解）。

## 未驗證

- hover 和 focus 狀態沒有畫出來比；被刪的選擇器都至少有一個名字在任何頁都沒出現。
