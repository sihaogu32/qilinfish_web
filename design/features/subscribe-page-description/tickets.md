# 訂閱頁的產品說明（subscribe-page-description）票單

- 規格：`design/features/subscribe-page-description/spec.md`
- 狀態：SD1、SD2 已完成（2026-12-22 驗收，提交 957b4e7、7e0f15d）；SD3 沒有開始。2026-12-22 使用者指示啟動隊友完成（規格 D5）

| 票單 | 行為 | 相依 | 狀態 |
|---|---|---|---|
| SD1 | 選方案那一頁有說明區塊，中英各一（行為 1–5） | 無 | 已完成（2026-12-22 驗收，提交 957b4e7） |
| SD2 | TR187 記下退件和這一輪的修改（行為 6） | 無 | 已完成（2026-12-22 驗收，提交 7e0f15d） |
| SD3 | 線上兩頁看得到區塊；重新提交 Paddle（目標的展示方式） | SD1、驗收、提交、push | 沒有開始 |

每張票單做完、測試全過時，存一份快照到 `.scratch/tickets/<票單>/`（改過的檔和測試輸出）。驗收前不提交。

共同規則：動手前先確認現在的檔和原型量的那一版相同（`license-server/LicenseServer.java` 的 `pageSubscribe()`、線上兩頁）。

## SD1　選方案那一頁的說明區塊

- 狀態：已完成（2026-12-22 驗收，提交 957b4e7）

- 範圍：`license-server/LicenseServer.java`（`pageSubscribe()` 和頁面樣式）、`license-server/SelfTest.java`。文字逐字照規格行為 2 的表；名稱照規格 F7。
- 驗收步驟：`powershell -File license-server\test.ps1`；在本機啟動伺服器，打開 `/` 和 `/en/` 截圖；拿掉區塊後的 HTML 和改之前相同。
- 預期證據：自測全過，通過的數目是基準加上新的檢查；中英兩張截圖和原型相同（加上第 1 句、中文用「你」）；結帳頁的 HTML 改前改後相同。
- 停止條件：規格的文字和線上來源頁面的現況不同；自測有原本就不過的項目。

## SD2　TR187 更新

- 狀態：已完成（2026-12-22 驗收，提交 7e0f15d）

- 範圍：`docs/tracking.md` 的 TR187。
- 驗收步驟：讀 TR187。
- 預期證據：寫了 2026-12-22 退件（信裡列的三項）、這一輪改了什麼、重新提交還沒有做。

## SD3　上線和重新提交

- 狀態：沒有開始

- 範圍：不改檔案。驗收、提交、push 之後，用部署金鑰跑 `ls-deploy`（`DEPLOY.md`）；使用者到 Paddle 後台重新提交。
- 驗收步驟：`curl https://trunifact.qilinfish.com/en/` 和 `/`，找 `id=about`；`ls-check`。
- 預期證據：線上兩頁有區塊；TR187 記下重新提交的日期和結果。
- 停止條件：這一張要等使用者驗收 SD1、SD2，並同意 push。
