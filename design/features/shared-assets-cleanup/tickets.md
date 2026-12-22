# 共用樣式和程式的清理・官網側（shared-assets-cleanup）票單

- 規格：`design/features/shared-assets-cleanup/spec.md`
- 狀態：已完成（2026-12-22 驗收，提交 a147aca、7ee0526、fc5e13e）。2026-12-21 使用者指示啟動隊友完成

| 票單 | 行為 | 相依 | 狀態 |
|---|---|---|---|
| SW1 | `qilinfish.css` 只留有頁面在用的規則（行為 1、2） | 無 | 已完成（2026-12-22 驗收，提交 a147aca） |
| SW2 | `qilinfish.js` 沒有問卷程式，`static/media/` 沒有 `bp_*`（行為 1、2、3） | 無 | 已完成（2026-12-22 驗收，提交 7ee0526） |
| SW3 | 過期的註解照現況；TR180 刪掉（行為 4） | SW1、SW2 | 已完成（2026-12-22 驗收，提交 fc5e13e） |

每張票單做完、測試全過時，存一份快照到 `.scratch/tickets/<票單>/`（改過的檔和測試輸出）。驗收前不提交。

共同規則：原型的清單是候選，不是結論。動手前先確認現在的檔和原型量的那一版相同；每一筆刪除對現況重查一次有沒有人用。

## SW1　樣式檔只留有頁面在用的規則

- 範圍：`backend/src/main/resources/static/css/qilinfish.css`。刪掉沒有任何頁在用的規則（官網的範本和彙整資訊包、`CompanyofOne` 的成品、閱讀頁、範例頁、提示詞都算使用者）。和內容不符的註解改成照現況。`.qf-field[hidden]` 留著。
- 驗收步驟：清理前後，對官網每一種頁（中、英）、4 份彙整資訊、部落格的地圖頁，兩種寬度，預設和打開兩種狀態，逐元素比計算樣式。
- 預期證據：行數 1629 → 約 1081；比對結果全部相同，或差異在原檔自己跑兩次時也出現；後端測試和基準相同。
- 停止條件：有一條要刪的規則，現況查到有頁在用。

## SW2　程式檔沒有問卷程式，媒體檔沒有孤兒

- 範圍：`backend/src/main/resources/static/js/qilinfish.js` 刪掉 `initSurveyForm`、`initContentSurvey`、`initSurveyDots`、`initProductsLens`、只給它們用的小函式和字串、`initSurveyVisuals` 的後半段。刪除 `backend/src/main/resources/static/media/` 的 `bp_chain`、`bp_desk`、`bp_mainframe`（jpg、mp4 各 3 個）。
- 驗收步驟：`node --check`；清理前後，對官網每一種頁和 4 份彙整資訊比捲完之後的 DOM 和 console；在兩個 repo 找 `bp_chain`、`bp_desk`、`bp_mainframe`。
- 預期證據：行數 1016 → 約 449；DOM 相同、沒有新的錯誤；`bp_*` 沒有任何引用、檔案不存在。
- 停止條件：有一段要刪的程式，現況查到有頁的屬性會觸發它。

## SW3　過期的註解和追蹤

- 範圍：`ArticlePackageRepository.java` 裡「same rule as CompanyofOne's export」的註解改成照現況（只改註解，不改程式）。`docs/tracking.md` 刪掉 TR180；第 4 行「兩邊都有一半的項目」的清單拿掉 TR180。
- 驗收步驟：在 `docs/tracking.md` 找 `TR180`；後端測試。
- 預期證據：`docs/tracking.md` 沒有 TR180；後端測試和基準相同。
- 停止條件：無。
