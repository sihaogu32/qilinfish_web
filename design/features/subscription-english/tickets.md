# 訂閱流程的英文版（subscription-english）票單

- 狀態：已完成（2026-12-15 驗收，提交 e9dded9、3faf293、051b62e、4cdec7e、552c3ef、5687b78、422b0fb；CompanyofOne aa1417f）
- 規格：`design/features/subscription-english/spec.md`
- 追蹤：CompanyofOne `docs/tracking.md` TR172

## 摘要

| 票單 | 交付的行為 | 負責 | 相依 | 狀態 |
|---|---|---|---|---|
| SE1 | `/en/` 前綴的英文頁（假付款模式整條路）、頁尾、連結檢查 | 伺服器 | — | 已完成（2026-12-15 驗收，提交 e9dded9） |
| SE2 | Paddle 模式的英文頁，傳 `locale` 給 Paddle.js | 伺服器 | SE1 | 已完成（2026-12-15 驗收，提交 3faf293） |
| SE3 | 每一頁的切換語言連結 | 伺服器 | SE1、SE2 | 已完成（2026-12-15 驗收，提交 051b62e） |
| SE4 | 兩封信改成英文 | 伺服器 | SE1 | 已完成（2026-12-15 驗收，提交 4cdec7e） |
| SE5 | 英文下載說明頁：8 張英文截圖和步驟 | 截圖＋伺服器 | SE1 | 已完成（2026-12-15 驗收，提交 552c3ef） |
| SE6 | 官網英文產品頁的按鈕連到 `/en/` | 官網 | — | 已完成（2026-12-15 驗收，提交 5687b78） |
| SE7 | 文件和術語表 | 整合 | SE1–SE6 | 已完成（2026-12-15 驗收，提交 422b0fb；CompanyofOne aa1417f） |

## 共同規則

- 實作只能照規格的決策清單（D1–D10）。要偏離就寫成偏離提案並停下那一張票單，先做不依賴它的票單。
- 動工前先確認現狀：`git log`、`git status`、改之前的測試基準（通過數、失敗數）。
- 每張票單做完、測試全綠，就把這張票單改過的檔案存一份快照到 `.scratch/tickets/<票單名>/`。驗收前不提交。
- 只停自己啟動的程序。密鑰不出現在檔案、紀錄、截圖、指令列參數、回報裡。
- 不改資料檔格式（D8），不改 Trunifact app，不改啟用用的 JSON API。

## SE1　`/en/` 前綴的英文頁（假付款模式）

- 範圍：`license-server/LicenseServer.java`、`SelfTest.java`。
- 行為：規格行為 1、2、3、10。`/en` 開頭的請求是英文，其他是中文。英文版涵蓋假付款模式走得到的每一頁：訂閱頁、填 email 頁、付款後的完成頁、兩種「找不到安裝檔」頁、「找不到這張圖」頁、其他 404、`/en/billing`、email 填錯的訊息、頁首、頁尾。頁尾連到官網 `/en/terms`、`/en/privacy`、`/en/refund`。英文用詞照規格行為 9。
- 連結檢查：自測新增一段，走過每一個英文頁，站內的 `href`、表單 `action`、轉址 `Location`、JS 的 `location.href` 不以 `/en/` 開頭就失敗。例外只有：安裝檔下載、圖片、`/api/`、切換語言的連結。
- 驗收步驟：跑自測；走一趟英文旅程（`/en/` 到 `/en/download/help`）；中文的 `/subscribe`、`/checkout`、`/download/help`、一個 404 頁和改之前逐 byte 比對。
- 預期證據：自測通過數相對基準；英文旅程每一頁的截圖；中文 4 頁的比對結果；連結檢查在故意放回一個漏洞時失敗的輸出。

## SE2　Paddle 模式的英文頁和 `locale`

- 範圍：`license-server/LicenseServer.java`、`SelfTest.java`。
- 行為：規格行為 1、2、6。英文版涵蓋 Paddle 模式的填 email 頁、擋住頁兩種、付款頁（含 JS 裡的狀態文字）、預設付款頁、「正在確認付款」頁、狀態頁、`start` 的錯誤訊息。付款後跳到 `/en/thanks`。`Paddle.Checkout.open` 和 `Paddle.Initialize` 傳 `locale`：英文頁 `en`，中文頁 `zh-TW`。
- 停止條件：Paddle sandbox 實跑時，結帳視窗沒有照 `locale` 顯示。
- 驗收步驟：自測（本機替身）；Paddle sandbox 實跑，英文頁和中文頁各開一次結帳視窗。
- 預期證據：自測通過數；兩種付款頁產生的程式碼；兩張結帳視窗截圖。

## SE3　切換語言的連結

- 範圍：`license-server/LicenseServer.java`、`SelfTest.java`。
- 行為：規格行為 4、D9。連結放在頁首區塊（`<div class=top id=top>`）的外面。中文頁顯示 `English`，英文頁顯示 `中文`，連到同一頁的另一個語言，保留查詢字串。用表單送出才到的頁面，連到另一個語言的填 email 頁。
- 驗收步驟：自測（原有的頁首檢查不改就通過）；每一種頁面各看一次連結的網址。
- 預期證據：自測通過數；中英各頁的切換連結清單。

## SE4　兩封信改成英文

- 範圍：`license-server/LicenseServer.java`、`SelfTest.java`。
- 行為：規格行為 5、D6、D8。授權碼信和驗證碼信只有英文版。信裡的說明頁連結是 `<public-url>/en/download/help`。不新增任何語言欄位。授權碼信裡的 Edge、Chrome 文字步驟用 SE5 核對過的英文按鈕名稱。
- 驗收步驟：自測（核對信的檢查改成英文）；中文旅程和英文旅程各收一次信；啟用 API 觸發一次驗證碼信。
- 預期證據：自測通過數；兩封信的內文；資料檔的欄數和改之前相同。

## SE5　英文下載說明頁

- 範圍：`license-server/assets/`（新增 8 張英文截圖）、`LicenseServer.java`（英文步驟）、`SelfTest.java`。
- 行為：規格行為 7、D4。英文說明頁用英文截圖，步驟裡的按鈕名稱照英文畫面逐字寫。中文說明頁和它的 8 張圖不變。「Windows 已保護您的電腦」那一步，英文頁只有文字。
- 拍法：用 `--lang=en-US` 和獨立的設定檔資料夾啟動 Edge、Chrome，不改使用者平常的瀏覽器設定。
- 停止條件：拍不到英文的下載警告；英文畫面的步驟和中文版對不起來。不自己退到中文截圖。
- 驗收步驟：8 張圖和步驟文字逐一對照；開英文說明頁和中文說明頁各一次。
- 預期證據：8 張圖；圖文對照表；兩個說明頁的截圖；瀏覽器版本。

## SE6　官網英文產品頁的按鈕

- 範圍：`backend/` 的 `ProductsController.java`、`products_content.html`、`ProductsContentControllerTest.java`。
- 行為：規格行為 8。英文產品頁的訂閱按鈕連到 `<訂閱伺服器網址>/en/`；中文產品頁維持 `<訂閱伺服器網址>/`。
- 驗收步驟：跑官網的測試；本機啟動官網，看中英產品頁的按鈕網址。
- 預期證據：測試通過數相對基準；兩個按鈕的 HTML。

## SE7　文件和術語表

- 範圍：`license-server/README.md`、`OPERATIONS.md`；這個 repo 的 `CONTEXT.md`；CompanyofOne 的 `CONTEXT.md`、`docs/tracking.md`。
- 行為：規格行為 9、D10。兩份文件寫出英文頁的網址規則、信件只有英文、英文截圖的檔名。CompanyofOne `CONTEXT.md` 的訂閱、授權碼、啟用補英文名稱，驗證碼的英文名稱寫在用到它的條目。
- 驗收步驟：讀改過的段落，和程式的行為對照。
- 預期證據：變更摘要。
