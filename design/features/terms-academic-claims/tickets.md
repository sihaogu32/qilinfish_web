# 服務條款加上考試、認證和代寫的三條（terms-academic-claims）票單

- 規格：`design/features/terms-academic-claims/spec.md`
- 核准：2026-12-24，使用者（規格核准後，使用者指示直接完成任務，票單由助理決斷）

| 票單 | 內容 | 相依 | 狀態 |
|---|---|---|---|
| TA1 | 服務條款第 8 段新增兩項、第 9 段新增一項，中文和英文 | 無 | 已完成（2026-12-24 驗收，提交 96c7ea7） |

只有一張票單：三條都在同一頁，一起看才看得出位置和用字是否一致。

## TA1　服務條款的三條

- 狀態：已完成（2026-12-24 驗收，提交 96c7ea7）
- 範圍：`backend/src/main/resources/templates/legal/terms_zh.html`、`terms_en.html`、`backend/src/test/java/com/qilinfish/website/controller/LegalPagesTest.java`、`backend/src/main/resources/application.yml`（只改日期）。
- 行為：規格行為 1–5。
- 停止條件：規格的原文裡有 `LegalPagesTest.FORBIDDEN` 的字；規格的句子和 Trunifact 現在的行為不符；要改清單以外的檔案。
- 驗收步驟：跑官網的整套測試；本機啟動官網，打開 `/terms`、`/en/terms`，第 8 段和第 9 段新增的句子和規格逐字相同，沒有列出的文字沒有變；三頁的日期是 2026-12-24。
- 預期證據：測試通過數相對基準；兩頁第 8、9 段的截圖；三頁的日期。
