# 產品頁方案表（product-plans）規格

- 狀態：已完成（2026-12-14 驗收，提交 4b74e2d、598e9f5、aa1023c；CompanyofOne 98699cb、9f35fe6）。F7 對 B11、V6 的偏離，使用者同日確認。
- 被取代：2026-12-16 起，B1、F3，以及 B9（只限 `/products` 的卡片標題和搜尋說明）由 `design/features/landing-page/spec.md` 取代（那份規格的 B1、F3、B12；見它的「取代的舊決定」表）。這份文件的內文不改寫。
- 票單：`design/features/product-plans/tickets.md`
- 追蹤：CompanyofOne `docs/tracking.md` TR169（縮小）、TR171、TR172
- 術語：CompanyofOne `CONTEXT.md` 的 Trunifact、Early Access、訂閱伺服器、學習區、腦力激盪區
- 前幾輪：這個 repo 的 `design/features/content-product/`（產品頁原本的五段）；CompanyofOne 的 `design/features/paddle-checkout/`、`paddle-live/`（訂閱伺服器，決定全部照舊）

## 目標

官網產品頁 `/products/content` 用一張方案表介紹 Trunifact 的訂閱方案，表裡的按鈕把買家帶到訂閱伺服器。官網只做介紹；選方案、填 email、結帳、發授權碼都在訂閱伺服器。

## 範圍

- **qilinfish_web：** 產品頁的模板、中英文案、控制器、一個設定值、`qilinfish.css`、產品頁的測試、`CONTEXT.md`、`docker-compose.yml` 和 `DEPLOY.md`（傳入訂閱伺服器網址）、content-product 規格和票單各加一行「被取代」的註記、這份規格和票單。
- **CompanyofOne：** `qilinfish.css` 的另一份（兩份逐字相同）、`CONTEXT.md` 兩個條目補英文名稱、`docs/tracking.md`。
- **不改：** `license-server/` 的任何檔案、Trunifact app 的程式、VPS。

## 現況（2026-12-14 讀檔與原型實測，qilinfish_web eaef64a）

- 產品頁五段：開場示範、為什麼平常做不到、實際案例、怎麼付費、階段說明加按鈕。唯一的按鈕連到 `/survey/content`。頁面沒有金額，沒有產品名稱。
- 官網任何地方都沒有連到訂閱伺服器的連結。訂閱伺服器回官網的連結只有頁尾的三個法律頁。
- 訂閱伺服器的流程：`/`（303 到 `/subscribe`）→ 方案卡 → `/checkout?plan=early-access` 填 email → Paddle 結帳 → `/thanks` 等付款通知，再顯示授權碼和下載。
- 問卷頁 `/survey/content` 唯一的入口是產品頁那顆按鈕。
- 原型（拋棄式副本，四輪）：定案的組合頭尾接通；官網改 6 個檔（加 79 行、刪 35 行）；`LicenseServer.java` 和 repo 的雜湊相同；訂閱伺服器自測 240 項全過；官網測試 110 項，6 項失敗，全部是產品頁的舊斷言。原型的付款用假的 Paddle API，付款通知由本機模擬。
- 沒有量過：真的 Paddle 結帳視窗（paddle-checkout 已驗收）；VPS 上的容器拿到設定值；線上 `qilinfish.com` 現在顯示什麼。

## 可觀察的行為

- **B1**　產品頁依序四段：開場示範、為什麼平常做不到、實際案例、方案。「怎麼付費」和「階段說明」兩段不存在。沒有實際案例時是三段（照舊的規則略過實際案例）。
- **B2**　「方案」是一張表：列是項目，欄是方案。現在一欄，欄名「Trunifact Early Access」（中英相同）。第一欄的欄名是「項目」／「Item」。段落標題是「方案」／「Plans」。
- **B3**　五列，依序：

  | 列（中／英） | 中文 | 英文 |
  |---|---|---|
  | 價格／Price | 每月 US$5；含稅的實際金額以 Paddle 結帳畫面為準 | US$5 per month; the amount you actually pay, including tax, is the amount shown at Paddle's checkout |
  | 電腦台數／Computers | 1 台；在新的電腦啟用後，舊的那台停止使用 | One computer; activating on a new computer stops the old one |
  | 平台／Platform | Windows 電腦上的桌面程式 | A desktop program for Windows computers |
  | 用途／Use | 學習區、腦力激盪區 | Learning zone, Brainstorming zone |
  | AI／AI | 不包含。用您自己的 API key 或本機模型；AI 的費用直接付給 AI 服務 | Not included. Use your own API key or a local model; you pay the AI service directly |

- **B4**　表格最後一列是按鈕「訂閱 Early Access」／「Subscribe to Early Access」，連到訂閱伺服器的入口（設定的網址加 `/`）。中英兩版連到同一個網址。
- **B5**　訂閱伺服器的網址是官網的一個設定值，沒有設定時是 `https://trunifact.qilinfish.com`。官網的程式和模板裡沒有訂閱伺服器的方案代號，也沒有 `/subscribe`、`/checkout` 這些路徑。
- **B6**　產品頁沒有連到 `/survey/content` 的連結。問卷頁本身不變，網址照樣打得開。
- **B7**　手機寬 390 時表格不用橫向捲動。
- **B8**　加一個方案時，只加設定（方案清單多一個代號）和那個方案的文案，不改模板和控制器。
- **B9**　入口頁 `/products` 不變，照舊不顯示金額。
- **B10**　`docker-compose.yml` 把訂閱伺服器的網址傳進官網容器；`DEPLOY.md` 的環境變數清單多一行。
- **B11**　兩份 `qilinfish.css`（`qilinfish_web` 和 CompanyofOne）逐字相同。
- **B12**　CompanyofOne `CONTEXT.md`：「學習區」條目加英文名稱 Learning zone，「腦力激盪區」條目加英文名稱 Brainstorming zone。
- **B13**　`qilinfish_web` `CONTEXT.md`：Trunifact 條目（當時用改名前的舊名）的「（名稱暫定）」改成「對外名稱是 Trunifact」。「訂閱」條目不動。
- **B14**　content-product 的 `spec.md` 和 `tickets.md` 標頭各加一行，寫明哪些條目由這份規格取代。內文不改寫。
- **B15**　CompanyofOne `docs/tracking.md`：TR169 改寫成剩下還沒處理的部分；TR171、TR172 的「還沒有實作」改成實作後的現況。

## 決策清單

| # | 決定 | 誰 | 日期 |
|---|---|---|---|
| D1 | 銜接方式：產品頁放連結到訂閱伺服器，結帳留在訂閱伺服器 | 使用者 | 2026-12-14 |
| D2 | 「還在打磨」那一塊換成方案說明，用比較表；只有一個方案也用表格 | 使用者 | 2026-12-14 |
| D3 | 產品頁只留「方案」，「怎麼付費」拿掉 | 使用者 | 2026-12-14 |
| D4 | 五列：價格、電腦台數、平台、用途、AI | 使用者 | 2026-12-14 |
| D5 | 「用途」只寫「學習區、腦力激盪區」，不加說明 | 使用者 | 2026-12-14 |
| D6 | 產品頁寫出 Trunifact：欄名「Trunifact Early Access」 | 使用者 | 2026-12-14 |
| D7 | 官網只做介紹，實際的訂閱在訂閱伺服器，兩邊獨立、分開；訂閱伺服器和 app 這一輪不改 | 使用者 | 2026-12-14 |
| D8 | 產品頁不留問卷入口；登記 TR171 | 使用者 | 2026-12-14 |
| D9 | 英文名稱：Learning zone、Brainstorming zone | 使用者 | 2026-12-14 |
| D10 | 英文產品頁照樣放訂閱按鈕；訂閱流程的英文版下一輪處理，登記 TR172 | 使用者 | 2026-12-14 |
| D11 | 按鈕連到訂閱伺服器的入口，不直接進填 email 的頁；訂閱伺服器頁首不加回官網的連結 | 助理由 D7 推出，使用者核准 | 2026-12-14 |
| D12 | 價格、電腦台數、平台、AI 四列的文字（取自服務條款和產品頁原有文案）；標題「方案」；按鈕文字如 B4 | 助理起草，使用者核准 | 2026-12-14 |
| D13 | 取代 content-product 的 B13、B14（只限產品頁）、B15、D6 後半（頁面不寫產品名）、D10、D19、D72；那份規格加註記指到這裡，內文不改寫 | 助理提，使用者核准 | 2026-12-14 |
| D14 | 術語表：CompanyofOne「學習區」「腦力激盪區」各補英文名稱；官網 Trunifact 條目（當時用改名前的舊名）的「（名稱暫定）」改成「對外名稱是 Trunifact」。官網「訂閱」的「方案依功能分級」這一輪不動，留在 TR169 | 助理提，使用者核准 | 2026-12-14 |
| D15 | 實作由 agent team 做；有疑慮先由 Fable 決斷，Fable 不能決斷的才問使用者；過程中要確實確認現狀 | 使用者 | 2026-12-14 |

## Fable 決斷（使用者授權，D15）

| # | 決斷 | 日期 |
|---|---|---|
| F1 | 跨票單共用的名稱：設定鍵 `qilinfish.subscription-server.url`，環境變數 `SUBSCRIPTION_SERVER_URL`，預設值 `https://trunifact.qilinfish.com`；方案清單 `qilinfish.plans`（現在是 `early-access`）；文案鍵 `pc.plans.*`；段落 `section#plans`；表格 class `pc-plans`；按鈕 id `plan-cta-<方案代號>`。 | 2026-12-14 |
| F2 | 設定值的預設是正式網址，不是本機網址：環境變數沒有傳進容器時，按鈕仍然連到正式的訂閱伺服器（TR170 的情況不會重演）。本機測試用環境變數或測試設定覆寫。 | 2026-12-14 |
| F3 | 段落眉標照其他三段的寫法（中英相同的英文）：`PLANS // what the subscription includes`。 | 2026-12-14 |
| F4 | `qilinfish.css` 的 `.pc-pay`、`.pc-pay__main`、`.pc-pay__notes` 只有「怎麼付費」那一段在用，同一輪刪掉。`.pd-stage` 還有入口頁和彙整資訊的提問框在用，不動。 | 2026-12-14 |
| F5 | 文案鍵 `pc.pay.*`、`pc.stage`、`pc.cta` 只有產品頁在用，同一輪刪掉。 | 2026-12-14 |
| F6 | 「不顯示金額」的舊斷言改成：產品頁的金額只出現在方案表的價格列；入口頁照舊搜不到金額（B9）。 | 2026-12-14 |
| F7 | **偏離 B11、V6，驗收時請使用者確認。** 動工前量到兩份 `qilinfish.css` 本來就不相同：CompanyofOne 那一份（`content/assets/css/qilinfish.css`）多 191 行「Article reading layout P3」（ui-redesign UR10、UR11，提交 015adcc、2c18bea），`qilinfish_web` 沒有任何一行是對方沒有的。要兩份逐字相同，就得把這 191 行套到官網，官網 `/blog/{slug}` 的彙整資訊版面會跟著變，超出這一輪的範圍。決斷：兩份各做同樣的改動（加表格的兩條規則、刪 `.pc-pay*`），原有的 191 行差異維持原狀。V6 改量：換行統一後兩份的差異，動工前和動工後都只有同一段 191 行。這個既有差異要不要同步，由使用者另外決定。 | 2026-12-14 |
| F8 | PP3 搜出的漏改：(1) `ProductsContentViewBinder.java` 和 `products_content.properties` 檔頭的註解還在描述舊的五段、「不寫產品名稱、不寫金額」，改註解，不改行為（PP1）。(2) `README.md` 的「後續」寫著 Trunifact（當時用改名前的舊名）的對外產品名稱未定，和 D6、D14 相反，改成已定為 Trunifact（PP3）。(3) `preview.html` 是 `tools/build_preview.py` 產生的整站快照，從 b0eddcc（2026-11-21）之後就沒有重新產生過，這一輪不重跑，記在 TR169。(4) `README.md` 第 19 行（情境卡連到問卷）在這一輪之前就和頁面不符，不動，驗收報告列出。 | 2026-12-14 |
| F9 | `.env.example` 本來就列了官網容器的變數（`LEGAL_NAME=`）。照同樣的格式加一節 `SUBSCRIPTION_SERVER_URL=`（值留空，註解寫明留空時是 `https://trunifact.qilinfish.com`），算在 PP2。 | 2026-12-14 |

## 採用的預設（不改變已決定的行為，驗收時列出）

- 表格沿用彙整資訊表格的樣式 `.bl-table`，加兩條規則讓它在手機寬不受 560px 最小寬度限制。
- 規格和票單放這個 repo；追蹤留在 CompanyofOne。快照存到 CompanyofOne 的 `.scratch/tickets/<票單>/`。
- 直接在 `qilinfish_web` 的工作目錄改，不開 worktree；不碰 `content/articles/09df222c/evidence.json`（使用者正在改）。
- 不寫 ADR；決定記在這份清單。

## 停止條件

- 要通過驗收就必須改 `license-server/` 或 Trunifact app 的程式。
- 動工時兩個 repo 有新的提交或未提交的改動，碰到這一輪要改的檔案。
- 發現範圍以外、還在使用被刪掉的文案鍵或樣式的檔案。

## 不做的事

- 訂閱伺服器的英文版（TR172）、問卷頁的去留（TR171）、問卷揭曉題和官網文件裡的「依功能分級」、Trunifact 改名前的舊名（TR169）。
- 買之前的下載入口、產品頁其他段落的改寫、入口頁。
- VPS 部署、Paddle 正式環境（paddle-live PL8，TR166）。

## 驗收方式

| # | 量什麼 | 預期 |
|---|---|---|
| V1 | 官網測試（`backend`） | 全過；舊斷言改成新行為的斷言；總數不少於動工前的 110 |
| V2 | 訂閱伺服器自測（`license-server\test.ps1`） | 全過，各段項數和動工前相同 |
| V3 | `git diff -- license-server/`、`git status -- license-server/` | 空的 |
| V4 | 本機起官網和訂閱伺服器，中英產品頁各按一次訂閱按鈕 | 到訂閱伺服器的方案卡（`/` 303 到 `/subscribe`） |
| V5 | 中英產品頁截圖，桌面寬 1280 和手機寬 390 | 符合 B1–B7 |
| V6 | 兩份 `qilinfish.css`（照 F7：換行統一後比較，動工前和動工後各一次） | 兩次的差異都只有同一段 191 行；這一輪在兩份加的行和刪的行逐字相同（原本寫「雜湊相同」，動工前量到做不到，見 F7） |
| V7 | 產品頁原始碼搜尋 | 沒有 `survey/content`、「怎麼付費」、`How you pay`、「還沒開放」；`US$` 只在價格列 |
| V8 | `docker compose config`（官網） | `qilinfish-web` 的環境變數裡有 `SUBSCRIPTION_SERVER_URL` |

不量並在驗收報告寫明：真的 Paddle 結帳、VPS 上的容器、線上網站。
