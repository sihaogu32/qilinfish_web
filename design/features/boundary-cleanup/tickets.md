# 邊界清理・官網側（boundary-cleanup）票單

- 規格：`design/features/boundary-cleanup/spec.md`
- 狀態：已完成（2026-12-21 驗收，提交 c9a06bd、c92da56、e1f72bb、c8fcdd7、5ee3d53）。2026-12-21 使用者核准動工

| 票單 | 行為 | 相依 | 狀態 |
|---|---|---|---|
| WC1 | 發版指令在這個專案（行為 1） | 無 | 已完成（2026-12-21 驗收，提交 c9a06bd） |
| WC2 | 操作文件和程式相符、狀態照現況（行為 2、3、5、7） | WC1 | 已完成（2026-12-21 驗收，提交 c92da56） |
| WC3 | 這個專案自己的追蹤文件（行為 4） | `CompanyofOne` 的 PC3（同一位隊友一起做） | 已完成（2026-12-21 驗收，提交 e1f72bb） |
| WC4 | 程式和設定檔的註解（行為 6） | 無 | 已完成（2026-12-21 驗收，提交 c8fcdd7） |
| WC5 | 低度和無法判斷的項目 | WC4 | 已完成（2026-12-21 驗收，提交 5ee3d53） |

每張票單做完、測試全過時，存一份快照到 `.scratch/tickets/<票單>/`（改過的檔和測試輸出）。驗收前不提交。

共同規則：掃描報告的每一項，動手前先打開原始檔重查。查了不成立的，回報、不改。每一處改動留下改前、改後的原文，和「它指向的東西現在存在」的證明。

## WC1　發版指令在這個專案

- 範圍：新檔 `license-server/deploy/release.ps1`（從 `CompanyofOne` 的 `tools/installer/release.ps1` 搬來；安裝檔的路徑用 `-Exe` 給，沒有給就找旁邊 `CompanyofOne\app\target\installer\out` 裡最新的）、`license-server/deploy/release.env.example`、`license-server/deploy/.gitignore` 加 `release.env`。`compose.yml`、`dot-env.example` 裡提到發版指令的註解。
- 驗收步驟：對本機假的 S3 端點（做法照 paddle-live PL5 驗收時的假端點）：上傳成功；同名再傳一次；檔名格式不對；`release.env` 少一個值；`-DryRun`。`git check-ignore -v license-server/deploy/release.env`。
- 預期證據：五次的輸出和結束碼（0、2、1、1、0）；帳密沒有出現在輸出和指令列；`release.env` 被忽略。
- 停止條件：不連真的 R2。真的上傳在 `CompanyofOne` 的 R1，由使用者做。

## WC2　操作文件和程式相符、狀態照現況

- 範圍：`license-server/OPERATIONS.md`（開頭的說明、第 2 節第 8 步、第 6 節改成在這個專案發版；第 1、9、10 步和第 12 節的「上線時驗證」逐項對紀錄；第 11 節引用的不存在的檔；還原說明信）、`DEPLOY.md`（`ADMIN-REQ` 寫進哪個檔、`ls-logs` 印哪些行、「上線一篇彙整資訊」）、`license-server/README.md`（「測試用」的標題、管理請求的標示、SSH 轉埠、`--paddle-api` 的預設、`start.ps1` 的參數表）、`README.md` 和 `CONTEXT.md` 的彙整資訊包說明、`deploy/tunnel-ingress.example.yml` 的步驟編號。
- 驗收步驟：每一處對照程式（`LicenseServer.java`、`deploy/` 的檔、`start*.ps1`）和提交紀錄。
- 預期證據：每一處改前、改後；對照的程式行號或提交。狀態從「上線時驗證」改成「已做」的每一項，附寫著它做過的紀錄（檔案行號或提交）；找不到紀錄的不改。

## WC3　這個專案自己的追蹤文件

- 範圍：新檔 `docs/tracking.md`（格式照 `CompanyofOne` 的）。從 `CompanyofOne` 的 `docs/tracking.md` 搬入只講官網、訂閱伺服器、Paddle、VPS、R2 的項目，和 TR151、TR185 的官網那一半；`README.md`「後續」一節的項目併入。每一筆的現況對照 2026-12-20 上線的紀錄更新；已經解決的不搬、直接在來源刪除並附證據。新增 F9 的兩筆待決（`W1`、`W2`）。`OPERATIONS.md` 開頭「`docs/tracking.md` 在 CompanyofOne」那一句交給 WC2 改。
- 驗收步驟：兩邊的追蹤文件逐筆對。
- 預期證據：搬入的每一筆在來源已經不在；筆數對照；每一筆的現況附證據。

## WC4　程式和設定檔的註解

- 範圍：根目錄 `.gitignore` 的 `data/` 標示；`LicenseServer.java` 的註解（「只接 sandbox」、預設設定檔、Chrome 按鈕名稱「還沒核對」、開頭的規格路徑）；官網後端的註解（訂閱伺服器網址「只寫在這一個地方」）；`qilinfish.js` 指向已刪除類別的註解；根目錄 `docker-compose.yml` 的舊註解；重新產生 `preview.html`。只改註解和說明文字，不改程式行為。
- 驗收步驟：`powershell -File license-server\test.ps1 -Port <自己的埠>`；官網後端的測試；`git check-ignore -v license-server/data/keys/server-private.pk8`。
- 預期證據：自測和官網測試相對基準；私鑰仍然被忽略；`preview.html` 和官網現在的頁面一致的證明。
- 註：`qilinfish.js` 改了要和 `CompanyofOne` 的那一份逐字相同（兩個 repo 的同步規則）。

## WC5　低度和無法判斷的項目

- 範圍：掃描報告的「低」和「無法判斷」。沒有程式讀的相依和設定、沒有頁面用的靜態檔：逐項證明沒有引用後刪除。寫死這台電腦路徑的腳本、用法說明少列的參數：改對。分不出來的：查得出來就處理，查不出來（例如要連 VPS 才知道的時區）就記進 `docs/tracking.md` 並寫原因。已經登記在 TR180（使用者 2026-12-17 決定這一輪不清的官網樣式殘留）的不動。
- 驗收步驟：自測；官網後端的測試；官網在本機啟動後每一頁回 200。
- 預期證據：每一項的搜尋條件和結果；測試相對基準。
