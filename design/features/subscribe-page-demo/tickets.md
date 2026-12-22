# 訂閱頁的操作示範（subscribe-page-demo）票單

- 規格：`design/features/subscribe-page-demo/spec.md`
- 狀態：已完成（2026-12-22 驗收；SP5 同日上線，線上是提交 a735ec2）。2026-12-22 使用者核准票單清單，同日指示啟動隊友完成
- 寫法說明：〔W 詞〕是被換掉的那個詞（U+6587 U+7AE0），寫法同規格

| 票單 | 行為 | 相依 | 狀態 |
|---|---|---|---|
| SP1 | 選方案頁：方案框在上，說明區塊有三段示範、功能說明和首頁截圖（行為 1–6、8） | 無 | 已完成（2026-12-22 驗收，提交 9ba716b） |
| SP2 | HEAD 請求（行為 7） | 無 | 已完成（2026-12-22 驗收，提交 79d9bb3） |
| SP3 | 服務條款、隱私權政策和信件範本的用字（行為 9） | 無 | 已完成（2026-12-22 驗收，提交 1c601d4） |
| SP4 | 文件：舊規格的註記、TR187 | SP1–SP3 | 已完成（2026-12-22 驗收，提交 43adb85） |
| SP5 | 上線：push、部署、量線上的頁面。使用者說了才做；重新提交 Paddle 由使用者做 | 驗收、提交 | 已完成（2026-12-22 上線並驗收，線上是提交 a735ec2；量到的結果在 `docs/tracking.md` TR187） |

每張票單做完、測試全過時，存一份快照到 `.scratch/tickets/<票單>/`（改過的檔和測試輸出）。驗收前不提交。

共同規則：動手前先確認現況（`git status`、`git log`、要改的那幾行現在的原文）。原型的檔是依據，但每一句照 app 畫面的字，動手前對 `CompanyofOne` 的 `main` 再查一次。

## SP1　選方案頁有操作示範

- 範圍：`license-server/LicenseServer.java`（說明區塊的內容、樣式、示範的 JS、方案框的順序、截圖的路由）、`license-server/SelfTest.java`、`license-server/assets/home-zh.jpg`、`home-en.jpg`、`design/features/subscribe-page-demo/prototype/subscribe-zh.html`、`subscribe-en.html`。
- 驗收步驟：`license-server\test.ps1`；啟動本機伺服器，打開 `/subscribe` 和 `/en/subscribe`，按上一步、下一步；關掉 JS 再開一次。
- 預期證據：自測全過，項數比基準多；伺服器送出的 `#about` 和原型檔逐字相同；英文頁除語言切換沒有中日韓字元；頁面上沒有〔W 詞〕／article 指產出；按鈕在第一個畫面內；每一步的截圖中英各 20 張；結帳頁改前改後逐字相同。
- 停止條件：`CompanyofOne` 的 `main` 上，示範照的畫面用字和原型不同，而且 D11–D13 沒有涵蓋。

## SP2　HEAD 請求

- 範圍：`license-server/LicenseServer.java`、`license-server/SelfTest.java`。
- 驗收步驟：對白名單的每個網址和 8 個不在白名單的網址，各送 GET 和 HEAD。
- 預期證據：白名單的 HEAD 和 GET 狀態碼、`Content-Type`、`Content-Length` 相同，沒有內容；`/thanks`、`/billing`、`/download`、`/api/*`、`/admin/*` 的 HEAD 照舊 404；POST、通知埠、管理埠的程式沒有改動。
- 停止條件：要讓 HEAD 通過，必須改到通知埠或管理埠。

## SP3　服務條款、隱私權政策和信件範本的用字

- 範圍：`backend/src/main/resources/templates/legal/terms_zh.html`、`terms_en.html`、`privacy_zh.html`、`privacy_en.html`；`license-server/OPERATIONS.md` 的信件範本；斷言這些字的測試。
- 驗收步驟：後端測試和基準比；在這幾個檔找〔W 詞〕和 article。
- 預期證據：每一處改前改後的原文；找不到指腦力激盪區產出的〔W 詞〕／article（`<article>` 標籤、部落格的〔W 詞〕不算）；後端測試數量和基準相同、全過；政策頁的修訂日期照之前修改時的做法處理，寫明依據。
- 停止條件：有一句照規則換完之後意思變了，而且行為 9 的表沒有寫。

## SP4　文件

- 範圍：`design/features/subscribe-page-description/spec.md` 加一句註記（行為 2 的區塊內容和 F2 由這一輪取代）；`docs/tracking.md` 的 TR187 記下第二次退件、這一輪的修改、還沒做的事。
- 驗收步驟：讀這兩處。
- 預期證據：改前改後的原文。
- 停止條件：無。

## SP5　上線

- 範圍：push 到 `origin/main`、`ls-deploy`、官網的部署；量線上的頁面；TR187 記下結果。
- 驗收步驟：`curl` 線上的 `/subscribe`、`/en/subscribe`（GET 和 HEAD）、兩張截圖、`qilinfish.com/terms` 和 `/en/terms`。
- 預期證據：線上的頁面有區塊、HEAD 回 200、條款是新的句子。
- 停止條件：使用者還沒有說上線。
