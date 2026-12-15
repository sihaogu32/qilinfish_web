# 訂閱流程的英文版（subscription-english）規格

- 狀態：已完成（2026-12-15 驗收，提交 e9dded9、3faf293、051b62e、4cdec7e、552c3ef、5687b78、422b0fb；CompanyofOne aa1417f）
- 票單：`design/features/subscription-english/tickets.md`
- 追蹤：CompanyofOne `docs/tracking.md` TR172（這一輪處理）、TR174（Trunifact 畫面的英文介面，下一輪）
- 術語：CompanyofOne `CONTEXT.md` 的訂閱、訂閱伺服器、授權碼、啟用、Early Access
- 前幾輪：這個 repo 的 `design/features/product-plans/`（英文產品頁的訂閱按鈕，D10 把英文版留到這一輪）、`license-server-move/`；CompanyofOne 的 `design/features/paddle-checkout/`、`paddle-live/`（訂閱伺服器的頁面和信件）

## 目標

英文讀者從官網英文產品頁按訂閱，到付款、收信、下載安裝檔，每一頁和每一封信都是英文。

## 範圍

- **qilinfish_web：** `license-server/`（`LicenseServer.java`、`SelfTest.java`、`assets/` 的英文截圖、`README.md`、`OPERATIONS.md`）；官網英文產品頁的訂閱按鈕網址和它的測試；`CONTEXT.md`。
- **CompanyofOne：** `CONTEXT.md` 四個條目補英文名稱、`docs/tracking.md`。
- **不改：** Trunifact app 的程式、啟用用的 JSON API、資料檔（`subscriptions.tsv`、`orders.tsv`）的格式、Paddle 後台的設定。

## 現況（2026-12-15 讀檔與原型實測，qilinfish_web 202cc78）

- 訂閱伺服器是單檔的 `license-server/LicenseServer.java`。每一頁、每一封信、每一則錯誤訊息都是寫死在程式裡的中文字串；`shell()` 固定寫 `lang=zh-Hant`。沒有範本引擎，沒有文字檔。
- 兩封信（授權碼信、驗證碼信）是純文字、只有中文。
- 伺服器不存語言，沒有傳 `locale` 給 Paddle.js；結帳視窗用瀏覽器的語言。
- 頁尾固定連到官網的 `/terms`、`/privacy`、`/refund`。
- 官網的中英產品頁按鈕都連到 `<訂閱伺服器網址>/`，不帶參數（product-plans B4）。
- 下載說明頁有 8 張截圖（Edge 5 張、Chrome 3 張），2026-12-08 在繁中 Windows 11 上拍的。
- 啟用用的 JSON API 只回英文的錯誤代碼，不含給人看的文字。

## 可觀察的行為

1. 訂閱伺服器的每一個買家頁面有英文版，網址是原路徑前面加 `/en`。`/en/` 轉到 `/en/subscribe`。英文頁是 `<html lang=en>`。
2. 英文頁裡的站內連結、表單、轉址、付款後的跳轉都留在 `/en/` 底下。頁尾連到官網的 `/en/terms`、`/en/privacy`、`/en/refund`。
3. 不帶前綴的網址永遠中文，不看瀏覽器語言，也不用 cookie。
4. 每一頁有一個切換語言的連結：中文頁顯示 `English`，英文頁顯示 `中文`，連到同一頁的另一個語言，保留查詢字串。用表單送出才到的頁面，連到另一個語言的填 email 頁。
5. 授權碼信和驗證碼信只有英文版，中文買家也收英文信。信裡的說明頁連結是 `/en/download/help`。
6. 付款頁傳語言給 Paddle.js：英文頁 `locale:'en'`，中文頁 `locale:'zh-TW'`。
7. 英文下載說明頁用 8 張英文截圖，步驟裡的按鈕名稱照英文畫面逐字寫。中文說明頁不變。
8. 官網英文產品頁的訂閱按鈕連到 `<訂閱伺服器網址>/en/`；中文產品頁不變。
9. 英文用詞照官網已用的：subscription、license code、verification code、activate。
10. 自測有一項連結檢查：走過每一個英文頁，站內的 `href`、表單 `action`、轉址 `Location`、JS 的 `location.href` 不以 `/en/` 開頭就失敗。例外：安裝檔下載、圖片、`/api/`、切換語言的連結。

## 決策清單

| 編號 | 內容 | 由誰決定 | 日期 |
|---|---|---|---|
| D1 | 語言用網址前綴 `/en/` 帶，不用 `?lang=` 加 cookie | 使用者 | 2026-12-15 |
| D2 | 不帶前綴的網址永遠中文，不看瀏覽器語言 | 使用者 | 2026-12-15 |
| D3 | 英文訂閱頁不寫「畫面目前只有繁體中文」；Trunifact 畫面的英文介面列入追蹤 TR174，下一輪處理 | 使用者 | 2026-12-15 |
| D4 | 英文下載說明頁重拍 8 張英文截圖 | 使用者 | 2026-12-15 |
| D5 | 訂閱伺服器每一頁放切換語言的連結 | 使用者 | 2026-12-15 |
| D6 | 所有的信一律英文 | 使用者 | 2026-12-15 |
| D7 | Paddle 結帳視窗跟著頁面的語言：英文頁 `en`，中文頁 `zh-TW` | 使用者 | 2026-12-15 |
| D8 | 伺服器不存語言，資料檔格式不變（由 D6 推導：信不分語言，就沒有東西要存） | Fable | 2026-12-15 |
| D9 | 切換連結放在頁首區塊（`<div class=top id=top>`）的外面，原有的頁首檢查不改（實作細節） | Fable | 2026-12-15 |
| D10 | 英文用詞照官網英文法律頁和產品頁已用的四個詞；兩份 `CONTEXT.md` 補英文對照。實作時修正：CompanyofOne `CONTEXT.md` 沒有「驗證碼」這個詞，只補訂閱、授權碼、啟用三個；這個 repo 的 `CONTEXT.md` 已經有 Subscription，沒有改 | Fable | 2026-12-15 |
| D11 | D6 也管手動寄的信：`OPERATIONS.md` 的發版通知和還原說明兩個範本改成英文，連結改成 `/en/download/help` | 使用者 | 2026-12-15 |

## 修訂的既有決定

- **product-plans B4**「中英兩版連到同一個網址」→ 英文版連到 `<訂閱伺服器網址>/en/`（由 D1）。
- **paddle-live 的信件內容**（中文的授權碼信、驗證碼信）→ 英文（由 D6）。
- **中文頁不再和現在逐 byte 相同**：每頁多一個切換連結（D5），付款頁多 `locale:'zh-TW'`（D7）。

## 實測依據（2026-12-15，原型在暫存資料夾，沒有動兩個 repo）

- 原型 A（`/en/` 前綴，假付款模式）：英文旅程每一步都是英文；中文的 4 頁和原版逐 byte 相同（那時還沒有切換連結）。在另一台裝置打開連結仍是英文。
- 原型 B（`?lang=en` 加 cookie）：沒有 cookie 的裝置、擋 cookie 的瀏覽器都變回中文；看瀏覽器語言的變體會判錯（英文瀏覽器的中文讀者、`zh-TW` 瀏覽器的英文讀者）。D1、D2 的依據。
- 原型 C（`/en/` 前綴，Paddle 模式，用自測的本機替身）：英文旅程 13/13 通過；付款頁的程式碼帶 `locale:'en'` 和 `/en/thanks` 的跳轉；連結檢查抓得到故意放回去的漏洞；原本的自測 239 通過、1 失敗（頁首要「剛好等於」`Trunifact 訂閱`，D9 避開）。
- 原型 A、C 在結帳和訂閱上存了語言欄位。D6 之後不需要它，實作比原型少一段。「信一律英文、不存語言」這個組合沒有另外跑過，**未驗證**。
- Paddle 文件（2026-12-15 讀 `developer.paddle.com/paddlejs/methods/paddle-checkout-open`）：`settings.locale` 存在；沒設時「the browser's default locale is used」；清單有 `en` 和 `zh-TW`，沒有 `zh-Hant`。

## 停止條件

1. Paddle.js 在真的瀏覽器裡沒有照 `locale` 顯示（要在 sandbox 實跑才看得到）。
2. 用 `--lang=en-US` 和獨立設定檔啟動 Edge、Chrome，拍不到英文的下載警告。不自己退到中文截圖。
3. 英文畫面上的按鈕文字和步驟對不起來（例如英文版的步驟數和中文版不同）。
4. 要改到範圍以外的檔案，或要改資料檔格式。

## 不做的事

- Trunifact 畫面的英文介面（TR174）。
- Paddle 自己寄的信、Paddle 客戶入口網站的語言。
- Paddle 後台的預設付款連結只能設一個網址，維持中文頁（由 D2）；英文買家用切換連結。
- 啟用用的 JSON API：只回錯誤代碼，不用改。
- Windows 的「Windows 已保護您的電腦」畫面跟系統語言走，英文說明頁這一步只有文字，和中文頁現在一樣。

## 驗收方式

- 自測全部通過，含新的連結檢查；和改之前的基準比對通過數。
- 假付款模式走一趟英文旅程，附每一頁的截圖和兩封信的內文。
- 中文旅程走一趟，列出每一頁和改之前的差別（預期只有切換連結和 `locale:'zh-TW'`）。
- Paddle sandbox 實跑：英文頁和中文頁各開一次結帳視窗，附截圖。
- 英文說明頁的 8 張截圖和步驟文字逐一對照。
- 官網英文產品頁的按鈕連到 `/en/`，測試通過。

## 驗收後要做

TR172 結案；兩份 `CONTEXT.md` 補英文對照；`license-server/README.md`、`OPERATIONS.md` 更新；這份規格和票單的狀態欄蓋驗收戳記。
