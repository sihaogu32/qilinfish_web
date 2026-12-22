# 邊界清理・官網側（boundary-cleanup）規格

- 狀態：已完成（2026-12-21 驗收，提交 c9a06bd、c92da56、e1f72bb、c8fcdd7、5ee3d53）。2026-12-21 使用者核准動工
- 票單：`design/features/boundary-cleanup/tickets.md`
- 同一輪的另外兩份在 `CompanyofOne`：`design/features/boundary-cleanup/`（產品側；完整的決策清單 D1–D13、F1–F9 在那裡）、`design/features/buyer-identity/`
- 來源：`CompanyofOne` 的 `docs/tracking.md` TR183；六個唯讀掃描（2026-12-21）

## 目標

這個專案的文件、指令和設定，沒有一處會讓人照著做出錯的事。發版（把安裝檔上傳到 R2）在這個專案做。

## 邊界（使用者 2026-12-21 決定）

產品那包（CompanyofOne）只做 app 和它的安裝檔。
發到哪裡、賣給誰，都是這個專案的事：訂閱伺服器、Cloudflare（R2、tunnel、寄信）、VPS、Paddle、上傳安裝檔、下載網域，以及這些東西的帳密和環境變數。

## 行為

1. 上傳安裝檔到 R2 的指令是 `license-server/deploy/release.ps1`。它的帳密讀同一個資料夾的 `release.env`；`release.env` 不進版控，`release.env.example` 進版控、只有名稱。指令的行為和搬家前相同：檔名格式不對就停止、同名的物件已經存在就拒絕並回 2、上傳後比對大小、印出公開網址。
2. `OPERATIONS.md`、`DEPLOY.md`、`license-server/README.md`、`README.md` 寫的每一個指令、參數、路徑、環境變數、紀錄檔名，都和現在的程式相符。沒有一步叫人到產品那包設帳密或上傳。
3. 文件裡「上線時驗證」「未確認」「還沒上線」的說法，對照 2026-12-20 上線的紀錄逐項更新：做過的寫日期和結果，還沒做的留著。
4. 這個專案有自己的 `docs/tracking.md`。官網、訂閱伺服器、Paddle、VPS、R2 的追蹤項目在這裡。從 `CompanyofOne` 搬來的項目沿用原來的 TR 編號；之後新的項目用 `W1`、`W2`…（D8、F8）。
5. 「上線一篇彙整資訊」的步驟照實寫：`CompanyofOne` 的 main 已經沒有匯出彙整資訊包的功能（buyer-standalone D13，程式在分支 `archive/comfyui-media`）。新的彙整資訊怎麼上官網記成追蹤文件的待決事項（F9）。
6. 程式和設定檔的註解不把過去的狀態寫成現況。根目錄 `.gitignore` 的 `data/` 規則標明它擋的是訂閱伺服器的私鑰和買家資料。
7. `/admin/ttl`、`/admin/status` 的文件不再寫「只給測試用」，寫明正式環境也能用、會改正式的狀態。要不要在正式環境關掉，記成追蹤文件的待決事項，這一輪不改行為（F9）。

## 做法的規則

- 掃描報告的每一項是候選，不是結論。動手前先打開原始檔重查；查了不成立的，回報、不改。
- 只拿掉殘留，不改伺服器和官網的行為。要改行為才修得掉的，停下來回報。
- 不連 VPS、不讀密鑰檔（`.env`、`backup.env`、`release.env`、`*.conf` 的真檔、`data/keys/`）、不真的上傳。
- 已完成的規格和票單是歷史，不改。

## 這一輪用到的決策（完整清單在 `CompanyofOne` 的 `design/features/boundary-cleanup/spec.md`）

| 編號 | 內容 | 由誰決定 | 日期 |
|---|---|---|---|
| D5 | 發版指令和 R2 的設定搬到這個專案 | 使用者 | 2026-12-21 |
| D8 | 官網和伺服器的追蹤項目搬到這個專案的 `docs/tracking.md`，沿用 TR 編號 | 使用者 | 2026-12-21 |
| D11 | 不加上傳前的檢查。2026-12-08 貯體裡的測試版是使用者為了測試流程刻意上傳的 | 使用者 | 2026-12-21 |
| D12 | 全部清理完、驗收後才發 0.0.1 | 使用者 | 2026-12-21 |
| D13 | 用 agent team（Opus）執行；有疑慮先問 Fable，Fable 不能決斷才問使用者；確實確認現狀 | 使用者 | 2026-12-21 |
| F8 | 新的追蹤項目用 `W1`、`W2`… | Fable 提，使用者核准 | 2026-12-21 |
| F9 | `/admin/ttl`、`/admin/status` 和「新的彙整資訊怎麼上官網」只改文件，行為記成待決 | Fable 提，使用者核准 | 2026-12-21 |

## 停止條件

- 重查後發現某一項要改伺服器或官網的行為才修得掉。
- 自測（`license-server\test.ps1`）或官網的測試在改完之後有新的失敗。
- 任何需要連 VPS、讀密鑰檔、或真的上傳的步驟。
