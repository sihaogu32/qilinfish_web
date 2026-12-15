# 政策頁寫明 AI 費用由買家自己負擔（policy-ai-costs）票單

- 狀態：已完成（2026-12-15 驗收，提交 1a0999f、3d38a4f）
- 規格：`design/features/policy-ai-costs/spec.md`
- 追蹤：CompanyofOne `docs/tracking.md` TR178

## 摘要

| 票單 | 交付的行為 | 相依 | 狀態 |
|---|---|---|---|
| PA1 | 服務條款第 4、6 段的新文字，中英文；最後更新日期 | — | 已完成（2026-12-15 驗收，提交 1a0999f） |
| PA2 | 退款政策第 4 段的新句子，中英文 | — | 已完成（2026-12-15 驗收，提交 3d38a4f） |

## 共同規則

- 實作只能照規格的決策清單（D1–D12）和行為裡的原文，一個字都不改。要偏離就寫成偏離提案並停下那一張票單。
- 動工前先確認現狀：`git log`、`git status`、改之前的測試基準（通過數、失敗數）。
- 每張票單做完、測試全綠，就把這張票單改過的檔案存一份快照到 `.scratch/tickets/<票單名>/`。驗收前不提交。
- 只停自己啟動的程序，用程序編號停，不用名稱停。
- 不改隱私權政策的內容、產品頁、版面、提供者名稱。

## PA1　服務條款第 4、6 段和日期

- 狀態：已完成（2026-12-15 驗收，提交 1a0999f）

- 範圍：`backend/src/main/resources/templates/legal/terms_zh.html`、`terms_en.html`、`backend/src/main/resources/application.yml`（只改 `qilinfish.legal.updated`）、`backend/src/test/java/com/qilinfish/website/controller/LegalPagesTest.java`（只新增 `theTermsSayTheBuyerProvidesTheAiAndPaysForIt()`）。
- 行為：規格行為 1、2、3、4、7。
- 停止條件：規格的原文裡有 `LegalPagesTest.FORBIDDEN` 的字；或要改清單以外的檔案。
- 驗收步驟：跑官網的整套測試；本機啟動官網，打開 `/terms`、`/en/terms`，第 4 段價格那一行和第 6 段的 7 句和規格逐字相同；`/privacy` 的日期是 2026-12-15、內容沒有變。
- 預期證據：測試通過數相對基準；`/terms`、`/en/terms` 第 4 段和第 6 段的截圖；三頁的日期。

## PA2　退款政策第 4 段

- 狀態：已完成（2026-12-15 驗收，提交 3d38a4f）

- 範圍：`backend/src/main/resources/templates/legal/refund_zh.html`、`refund_en.html`、`LegalPagesTest.java`（只新增 `theRefundPolicySaysAiCostsAreNotRefunded()`）。
- 行為：規格行為 5、6。
- 停止條件：同 PA1。
- 驗收步驟：跑官網的整套測試；本機啟動官網，打開 `/refund`、`/en/refund`，第 4 段最後一個段落和規格逐字相同，整頁仍是 8 段。
- 預期證據：測試通過數相對基準；`/refund`、`/en/refund` 第 4 段的截圖。
