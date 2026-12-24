# 對外頁面改成兩個區塊，發 0.0.3（two-zone-release）票單

- 規格：`design/features/two-zone-release/spec.md`
- 核准：2026-12-24，使用者（規格核准後，使用者指示啟動 agent team 完成任務，票單由助理決斷）

| 票單 | 內容 | 相依 | 狀態 |
|---|---|---|---|
| TZ1 | 訂閱頁：圖說、兩段示範、表、兩張首頁截圖 | 無 | 已完成（2026-12-24 驗收，提交 66346f1） |
| TZ2 | 官網產品頁剩五段，方案表的用途 | 無 | 已完成（2026-12-24 驗收，提交 1e3b71e） |
| TZ3 | 服務條款和隱私權政策的六處 | 無 | 已完成（2026-12-24 驗收，提交 dd4cd37） |
| TZ4 | 部落格文章頁尾那一行拿掉 | 無 | 已完成（2026-12-24 驗收，提交 f220eba） |
| TZ5 | 信件範本、術語表、README、`preview.html` | TZ1–TZ4 | 已完成（2026-12-24 驗收，提交 e34549d） |
| TZ6 | 版本 0.0.3：版本號、安裝檔、上傳、安裝測試 | 無 | 已完成（2026-12-24 驗收，提交 CompanyofOne ba7898e） |
| TZ7 | 上線：push、部署兩個網站、切下載連結、量線上、收尾 | TZ1–TZ6 | 已完成（2026-12-24 驗收，提交 4334c00） |

## TZ1　訂閱頁

- 範圍：`license-server/LicenseServer.java`（`ABOUT_ZH`、`ABOUT_EN`、`:924` 的註解）、`license-server/SelfTest.java`、`license-server/assets/home-zh.jpg`、`home-en.jpg`。
- 行為：規格行為 7–10。
- 停止條件：兩段示範拿掉導覽列項目後，步數不是 7 和 5；要改規格沒有列出的對外文字。
- 驗收步驟：跑 `license-server/test.ps1`；本機啟動訂閱伺服器，打開 `/subscribe`、`/en/subscribe`，看圖說、兩段示範、表和新截圖；示範的上一步、下一步按鈕各按到底。
- 預期證據：自測 PASS 數相對基準（475）；中英文訂閱頁的截圖；兩張新截圖。

## TZ2　官網產品頁

- 範圍：`backend/src/main/resources/templates/products_content.html`、`i18n/products_content.properties`、`products_content_en.properties`、`resources/landing/brainstorm-zh.json`、`brainstorm-en.json`（刪除）、`LandingDemoRepository.java`、`LandingDemoModel.java`、`ProductsController.java`、`ProductsContentViewBinder.java`、`static/css/qilinfish.css`（`.pc-stats`）、`templates/fragments/landing.html`（註解）、`templates/fragments/layout.html`（CSS 和 JS 的版本字串）、`ProductsContentControllerTest.java`、`LandingDemoRepositoryTest.java`。
- 行為：規格行為 11–12，決策 F5。
- 停止條件：刪掉的程式還有別處使用。
- 驗收步驟：跑官網的整套測試；本機打開 `/products/content`、`/en/products/content`，五段，方案表的用途是兩個區塊。
- 預期證據：測試數相對基準（132）；中英文產品頁的截圖。

## TZ3　服務條款和隱私權政策

- 範圍：`templates/legal/terms_zh.html`、`terms_en.html`、`privacy_zh.html`、`privacy_en.html`、`LegalPagesTest.java`、`application.yml`（只改日期，部署當天）。
- 行為：規格行為 1–6。
- 停止條件：規格的句子裡有 `LegalPagesTest.FORBIDDEN` 的字；條款的段數或段落 id 變了。
- 驗收步驟：跑官網的整套測試；本機啟動官網（設了 `LEGAL_NAME`），打開四頁，六處和規格逐字相同，沒有列出的文字沒有變。
- 預期證據：測試數；四頁相關段落的截圖。

## TZ4　部落格文章頁尾

- 範圍：`i18n/blog.properties`、`blog_en.properties`、`templates/blog/article.html`、`templates/blog/map.html`、`static/js/canvas.js`、`static/css/canvas.css`、`static/css/qilinfish.css`（`.bl-sourced`）、`model/ArticlePackageModel.java`（註解）、`BlogControllerTest.java`。
- 行為：規格行為 13。
- 停止條件：`.bl-sourced` 還有別處使用。
- 驗收步驟：跑官網的整套測試；本機打開一篇有證據標記的文章和它的全貌閱讀頁，頁尾沒有那一行，版面正常。
- 預期證據：測試數；兩頁頁尾的截圖。

## TZ5　信件範本、術語表、README、preview

- 範圍：`license-server/OPERATIONS.md`、`CONTEXT.md`、`README.md`、`preview.html`（用 `tools/build_preview.py` 產生）。
- 行為：規格行為 14–16。
- 停止條件：`preview.html` 重新產生後，不同的頁面超出產品頁和部落格頁。
- 驗收步驟：讀三份文件的 diff；`preview.html` 的 diff 只在預期的頁面。
- 預期證據：diff 摘要。

## TZ6　版本 0.0.3

- 範圍：CompanyofOne 的 `app/pom.xml`；`~/.claude/skills/trunifact-release-deploy/SKILL.md`（拿掉 `articleapp.articles-dir`、`articleapp.candidates-dir`）。
- 行為：規格行為 17 的前半（版本號、安裝檔）。上傳和安裝測試是對外動作，使用者當輪說了才做。
- 停止條件：整套測試沒有全過；R2 已經有 `Trunifact-0.0.3.exe`。
- 驗收步驟：照發行技能 B 的第 1–6 步。
- 預期證據：測試數；安裝檔的大小和 SHA-256；下載回來的雜湊相同；安裝後登錄的版本是 0.0.3，啟動後 `http://127.0.0.1:8765/` 有回應。

## TZ7　上線

- 範圍：`git push`；`ls-deploy`、`deploy-build`；VPS `.env` 的 `RELEASE_URL`（使用者）；`docs/tracking.md`（W9 結案、TR187 記下這次上線）；這份票單和規格的戳記。
- 行為：規格行為 17 的後半、18。
- 停止條件：使用者沒有確認「現在沒有訂閱中的買家」（規格的停止條件）；部署的結束碼不是 0。
- 驗收步驟：照發行技能 A 和 B 的第 7 步量線上。
- 預期證據：`/download` 的 `Location` 是 `Trunifact-0.0.3.exe`；兩個網站各頁的狀態碼；線上頁面沒有「腦力激盪區」；`/terms` 的日期。
