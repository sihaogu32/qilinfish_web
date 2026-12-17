# 三頁政策參考同類產品補強（policy-peer-review）票單

- 規格：`design/features/policy-peer-review/spec.md`
- 核准：2026-12-16，使用者

| 票單 | 內容 | 相依 | 狀態 |
|---|---|---|---|
| PP1 | 服務條款和退款政策 | 無 | 已完成（2026-12-17 驗收，提交 1acc1d6） |
| PP2 | 隱私權政策 | 無 | 已完成（2026-12-17 驗收，提交 935b3bd） |

兩張票單可以平行做。`LegalPagesTest.java` 兩張都會改，各改自己的部分。`application.yml` 的日期由整合的人改。

## PP1　服務條款和退款政策

- 狀態：已完成（2026-12-17 驗收，提交 1acc1d6）
- 範圍：`backend/src/main/resources/templates/legal/terms_zh.html`、`terms_en.html`、`refund_zh.html`、`refund_en.html`、`LegalPagesTest.java`。
- 行為：規格行為 1–10。
- 停止條件：規格的原文裡有 `LegalPagesTest.FORBIDDEN` 的字；規格的句子和 Trunifact 現在的行為不符；要改清單以外的檔案。
- 驗收步驟：跑官網的整套測試；本機啟動官網，打開 `/terms`、`/en/terms`、`/refund`、`/en/refund`，改過的句子和規格逐字相同，沒有列出的文字沒有變。
- 預期證據：測試通過數相對基準；四頁改過的段落的截圖。

## PP2　隱私權政策

- 狀態：已完成（2026-12-17 驗收，提交 935b3bd）
- 範圍：`backend/src/main/resources/templates/legal/privacy_zh.html`、`privacy_en.html`、`LegalPagesTest.java`、`backend/src/main/resources/application.yml`（只改日期）。
- 行為：規格行為 11–15。
- 停止條件：同 PP1。
- 驗收步驟：跑官網的整套測試；本機啟動官網，打開 `/privacy`、`/en/privacy`，共 11 段，第 6、8、9 段和規格逐字相同；三頁的日期是 2026-12-16。
- 預期證據：測試通過數相對基準；第 6、8、9 段的截圖；三頁的日期。
