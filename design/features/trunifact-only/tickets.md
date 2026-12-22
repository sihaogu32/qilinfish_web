# 官網只留 Trunifact（trunifact-only）票單

- 規格：`design/features/trunifact-only/spec.md`
- 核准：2026-12-17，使用者
- 狀態：已完成（2026-12-17 驗收，提交 97cf337、c08271b、7afe599）

| 票單 | 內容 | 相依 | 狀態 |
|---|---|---|---|
| TO1 | 產品方案頁、查核產品頁、問卷、關於頁、隱私權政策、頁尾的聯絡入口（B1–B5、B7、B9） | 無 | 已完成（2026-12-17 驗收，提交 97cf337） |
| TO2 | 彙整資訊不顯示提問框（B6） | TO1 | 已完成（2026-12-17 驗收，提交 c08271b） |
| TO3 | 說明文件、部署檔、預覽工具；登記 TR180 | TO1、TO2 | 已完成（2026-12-17 驗收，提交 7afe599） |

三張票在各自的 worktree 平行做，再由一個整合者合併，驗 B8 和整套測試（D10）。

每張票的共同規定：

- 動手前先確認現狀：`git status`、`git log -3`，讀要改的檔案和它的測試，和規格對一次。對不上時停下來問 Fable，回報裡寫出確認過什麼。
- 不改規格、票單、`CONTEXT.md`、`CLAUDE.md`。不提交到 `main`，不 push，不連 VPS。
- 不碰使用者未提交的 `content/articles/09df222c/evidence.json`。
- 只停自己啟動的程序，用自己的埠和自己的資料夾。
- 測試全綠時存快照到主 repo 的 `.scratch/tickets/<票單>/`。

## TO1　產品方案頁、問卷、關於頁、隱私權政策

- 狀態：已完成（2026-12-17 驗收，提交 97cf337）
- 範圍：B1–B5、B7、B9（B9 在 2026-12-17 整合時加入，D11）。`backend/` 的控制器、模型、ViewBinder、資料存取、模板、i18n、設定、`pom.xml` 的 SQLite 相依、13 個圖片和影片，以及對應的測試。不動彙整資訊頁（TO2）和說明文件（TO3）。
- 停止條件：要刪的圖片或影片還有別的頁面在用；規格的句子和 `LegalPagesTest` 的禁用字衝突；要改共用的 `qilinfish.css` 或 `qilinfish.js`。
- 驗收步驟：`/products` 和英文頁直接打開 Trunifact 產品頁（D12）；打開 `/about`、`/privacy` 和英文頁，和規格逐字相同；四個舊網址（中英）回 302 到對應語言的 `/products`；POST 回 405；每一頁的頁尾都有「聯絡我們」，打得開。
- 預期證據：測試結果相對基準；中英文截圖；轉址和 POST 的回應碼。

## TO2　彙整資訊不顯示提問框

- 狀態：已完成（2026-12-17 驗收，提交 c08271b）
- 範圍：B6。`ArticlePackageRepository`、`ArticlePackageModel`、`ArticleMapBuilder`、`ArticleMapModel`、`templates/blog/article.html`、`templates/blog/map.html`、`i18n/blog*.properties`，以及對應的測試。不動 `content/`。
- 停止條件：拿掉提問框後，彙整資訊其他內容和原檔不同；全貌閱讀的事實點數或證據卡數和改動前不同。
- 驗收步驟：中英四份彙整資訊的兩種閱讀方式都打得開，沒有提問框；事實點數和證據卡數和改動前相同；提問框不是剛好一個、或框裡有連結的彙整資訊包，照舊拒絕啟動。
- 預期證據：測試結果相對基準；四份彙整資訊改動前後的點數對照；中英文截圖。

## TO3　說明文件、部署檔、預覽工具

- 狀態：已完成（2026-12-17 驗收，提交 7afe599）
- 範圍：`README.md`、`DEPLOY.md`、`docker-compose.yml`、`backend/Dockerfile`、`tools/build_preview.py`；CompanyofOne `docs/tracking.md` 加一列 TR180。B4：volume 和匯出答案的步驟留著。
- 停止條件：改動會讓已存在的 `qilinfish-data` volume 或 `/data/survey.db` 不見。
- 驗收步驟：`python tools/build_preview.py` 跑得完，產生的預覽沒有收掉的頁面；`docker compose config` 通過，volume 還在；README 沒有描述已經刪除的檔案。
- 預期證據：預覽工具的輸出；compose 檢查的輸出；README 的修改摘要。
