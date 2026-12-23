# 訂閱頁刪掉功能說明文字（subscribe-page-trim）票單

- 規格：`design/features/subscribe-page-trim/spec.md`
- 狀態：ST1 已完成（2026-12-23 驗收，提交 c220ed6）；ST2 已完成（2026-12-23 上線並驗收，線上是提交 cac48c8；量到的結果在 `docs/tracking.md` TR187）。2026-12-23 使用者核准票單清單

| 票單 | 行為 | 相依 | 狀態 |
|---|---|---|---|
| ST1 | 中英文訂閱頁沒有四段功能說明和引言第二句（行為 1–3） | 無 | 已完成（2026-12-23 驗收，提交 c220ed6） |
| ST2 | 上線：push、部署、量線上的頁面。使用者說了才做；重新提交 Paddle 由使用者做 | ST1 驗收並提交 | 已完成（2026-12-23 上線並驗收，線上是提交 cac48c8；量到的結果在 `docs/tracking.md` TR187） |

票單做完、測試全過時，存一份快照到 `.scratch/tickets/<票單>/`（改過的檔和測試輸出）。驗收前不提交。

## ST1　中英文訂閱頁沒有四段和引言第二句

- 範圍：`license-server/LicenseServer.java`、`license-server/SelfTest.java`（加檢查）、`design/features/subscribe-page-demo/prototype/subscribe-zh.html`、`subscribe-en.html`、`design/features/subscribe-page-demo/spec.md`（註記被取代）。
- 相依：無。
- 驗收步驟：
  1. 跑 `powershell -File license-server\test.ps1`。預期最後一行是 `SELFTEST 全部通過`。
  2. 啟動本機伺服器，打開 `/subscribe` 和 `/en/subscribe`。預期三個示範框後面直接是下一個標題，引言只有一句。
- 預期證據：自測輸出；改前改後的中英文頁截圖。
- 停止條件：要刪掉這四段，必須改到示範框裡的字或行為 3 列的其他內容。
- 狀態：已完成（2026-12-23 驗收，提交 c220ed6）。

## ST2　上線

- 範圍：push 到 `origin/main`、`ls-deploy`；量線上的頁面；結果記進 `docs/tracking.md` TR187。重新提交 Paddle 由使用者做。
- 相依：ST1 驗收並提交。
- 驗收步驟：`curl` 線上的 `https://trunifact.qilinfish.com/subscribe` 和 `https://trunifact.qilinfish.com/en/subscribe`。
- 預期證據：兩頁的 GET 都回 200；頁面沒有四段和引言第二句。
- 停止條件：使用者還沒有說上線。
- 狀態：已完成（2026-12-23 上線並驗收，線上是提交 cac48c8；量到的結果在 `docs/tracking.md` TR187）。
