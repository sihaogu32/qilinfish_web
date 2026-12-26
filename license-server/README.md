# 訂閱伺服器

Trunifact 的訂閱伺服器。同一支 `LicenseServer.java` 是本機測試用的伺服器，也是 VPS 上正式的伺服器（`deploy/compose.yml` 用 `--mode paddle` 啟動；部署和操作見 `OPERATIONS.md`）。有兩種模式，用啟動參數 `--mode` 切換：

- **假付款模式**（`--mode fake`，預設）：本機替身，規格（在旁邊的 CompanyofOne repo）`design/features/subscription-install/spec.md` 行為 1–8。
- **Paddle 模式**（`--mode paddle`）：接 Paddle 結帳和通知，規格（在旁邊的 CompanyofOne repo）`design/features/paddle-checkout/spec.md`、
  `design/features/paddle-live/spec.md`。sandbox 或正式環境由 `PADDLE_API_KEY` 的開頭決定。見下面「Paddle 模式」一節。

只聽 `127.0.0.1`，不用 cookie。只用 JDK 21，不加相依。

## 三個埠和對外網址（paddle-live PL1）

| 埠 | 預設 | 開什麼 |
|---|---|---|
| 主埠 `--port` | 18080 | 訂閱頁、結帳、完成頁、下載、給 Trunifact 的 `/api/`。`/admin/` 開頭的每一條路徑都回 404 |
| 通知埠 `--webhook-port` | 主埠 + 1 | 只有 Paddle 模式開，只有 `/webhooks/paddle` |
| 管理埠 `--admin-port` | 主埠 + 2 | 只有 `/admin/`，只綁 127.0.0.1。不經 tunnel。本機測試時在同一台電腦呼叫；正式環境綁在容器裡的 127.0.0.1，容器外連不到（VPS 本機和 SSH 轉埠都連不到），用 `docker exec trunifact curl …` 呼叫（`OPERATIONS.md` 第 5 節） |

- `--site-url <網址>`（預設 `https://qilinfish.com`）：每一頁的頁尾連到 `<網址>/terms`、`/privacy`、`/refund`；英文頁連到 `<網址>/en/terms`、`/en/privacy`、`/en/refund`。
- `--public-url <網址>`（預設 `http://127.0.0.1:<主埠>`）：信和頁面裡的連結用它，例如 `https://trunifact.qilinfish.com`。

## 寄信（paddle-live PL2）

- 環境變數 `CF_ACCOUNT_ID` 和 `CF_EMAIL_API_TOKEN` **都有**時，經 Cloudflare Email Sending 的 REST API 寄出：
  `POST <--mail-api>/accounts/<CF_ACCOUNT_ID>/email/sending/send`，`Authorization: Bearer <CF_EMAIL_API_TOKEN>`，
  JSON 欄位 `from`、`to`、`subject`、`text`（純文字）。`--mail-api` 是 API 的 base，預設 `https://api.cloudflare.com/client/v4`；
  自測指向假的 API。寄件人 `--mail-from`，預設 `qilinfish@qilinfish.com`。
- 少一個就照舊寫成 `outbox\` 的檔案（自測用這個模式）。
- 真的寄信在另一個執行緒依序做，不擋請求。寄信失敗時：授權碼照樣產生、完成頁照樣顯示；`server.log` 寫
  `MAIL-ERR <種類> to=<email> cloudflare -> <狀態碼> <錯誤訊息>`；信存成 `outbox\<時間>-<種類>-failed.txt`，可以手動補寄。
  紀錄不寫 token。
- 授權碼信（主旨 `Your Trunifact license code`）和驗證碼信（主旨 `Your Trunifact verification code`）只有英文版，
  中文頁買的也收英文信（subscription-english D6）。伺服器不存買家的語言，資料檔格式不變（D8）。
- 授權碼信寫固定的下載連結 `<public-url>/download`、Edge 和 Chrome 的文字步驟、英文說明頁 `<public-url>/en/download/help`。

## 驗證碼限速（paddle-live D17）

同一個 email（轉小寫、去空白；有沒有訂閱都一樣算）：兩次請求至少隔 `--otp-min-gap-seconds`（預設 60）秒，
一小時最多 `--otp-max-per-hour`（預設 5）次。「已經有訂閱」的信用同一組數字。超過時 `POST /api/activate/email/start` 回 429
`{"error":"too-many-requests","retry_after":N}`（N 是秒數，另有 `Retry-After` 標頭），不寫信，之前的驗證碼照樣有效。
有訂閱的 email 另外記，不設上限；其他 email 最多記 `--otp-starts-max`（預設 10,000）個，滿了丟最舊的，不擋客戶。
計數只放在記憶體，重啟就清空。

## 結帳限速（Paddle 模式）

`POST /start`（填 email、按下一步）：每個來源每分鐘最多 `--start-per-source`（預設 5）次，
全部來源合計每分鐘最多 `--start-per-minute`（預設 60）次。超過回 429。`--start-window-seconds`（預設 60）只給自測用。
來源是 `CF-Connecting-IP` 標頭（Cloudflare 填的訪客 IP）。只有 cloudflared 連得到伺服器時這個標頭才可信，
所以 compose 不開主機埠（`deploy/compose.yml` 沒有 `ports:`，見 `OPERATIONS.md`「架構」）。
來源 IP 只放在記憶體，每 10 秒清掉過期的，最多留兩分鐘；不寫進任何檔案（包括紀錄檔）。重啟就清空。

## 請求內容的上限

一般請求的內容最多 16 KB，Paddle 通知最多 1 MB，超過回 413。收完一個請求最多 10 秒。
這些由伺服器自己設定，不用改 compose。10 秒是 JDK 的 `-Dsun.net.httpserver.maxReqTime`，自己用 `-D` 給了就照用。

## 紀錄檔

| 檔案 | 內容 | 上限 |
|---|---|---|
| `server.log`、`server.log.1` 到 `.19` | 重要的事：啟用、換電腦、訂閱、付款通知、寄信、對帳、管理（包括 ADMIN-REQ）、啟動、警告 | 50 MB × 20 檔，共 1 GB |
| `requests.log`、`requests.log.1` 到 `.39` | 其他：一般請求（REQ）、換金鑰（KEY）、打錯和限速、下載和說明頁、結帳和查 Paddle（PRECHECK、CHECKOUT、PADDLE-API）、驗簽失敗 | 50 MB × 40 檔，共 2 GB |

- 處理請求時的錯誤（ERR）寫在 `requests.log`。
- 滿 50 MB（`--log-max-bytes`，預設 52428800）時換檔：`server.log` 改名成 `server.log.1`，原本的 `.1` 改成 `.2`，依此類推；編號越大越舊，超過上限的最舊一個刪掉。
- 一行最多 2,000 字，超過的截掉。
- 來源 IP 不寫進紀錄。沒有付款的人的 email 也不寫：網址上的 `email=` 在紀錄裡寫成 `email=…`。
- 每日備份包含 `server.log*`，不含 `requests.log*`（`OPERATIONS.md` 第 7 節）。

## 說明頁 `GET /download/help`

怎麼通過 Edge 和 Chrome 對未簽章安裝檔的警告，附 8 張截圖。截圖放在這個檔旁邊的 `assets\`
（`edge-1.png`…`edge-5.png`、`chrome-1.png`…`chrome-3.png`），網址 `/download/help/<檔名>`。
英文說明頁 `/en/download/help` 用英文截圖 `en-edge-1.png`…`en-edge-5.png`、`en-chrome-1.png`…`en-chrome-3.png`
（網址一樣是 `/download/help/<檔名>`），8 張都在 `assets\`。部署時 `assets\` 要跟著
`LicenseServer.java` 一起複製（或用 `--assets <資料夾>` 指定）。`assets\` 或某一張圖不見時：說明頁照樣回 200，
那一步只留文字；`server.log` 寫 `HELP missing <檔名>`；那張圖的網址回 404。

## 下載 `GET /download`（paddle-live PL3）

信和付款完成頁的固定連結。`--release-url <網址>` 有給時 302 到那個網址（目前發行的安裝檔，換版時改這個參數重啟）；
沒有給時 302 到本機的 `/download/<downloads\ 裡最新的 Trunifact*.exe>`；兩者都沒有回 404「找不到安裝檔」。
轉址回應帶 `Cache-Control: no-store`，瀏覽器不會記住舊的轉址。`server.log` 寫 `DOWNLOAD-REDIRECT <網址>`。
有 `--release-url` 時，本機沒有安裝檔也照樣顯示下載按鈕。

## 啟動和停止

```powershell
powershell -File license-server\start.ps1              # http://127.0.0.1:18080/subscribe
powershell -File license-server\stop.ps1
```

`start.ps1` 的參數：`-Port`（預設 18080）、`-Data`（預設 `license-server\data`）、
`-TtlSeconds`（金鑰有效期，預設 86400 = 1 天）、`-OtpSeconds`（驗證碼有效期，預設 600）、
`-OtpMinGapSeconds`（驗證碼兩次請求的最短間隔，預設 60）、`-OtpMaxPerHour`（一小時最多幾次，預設 5）、
`-SiteUrl`、`-PublicUrl`（有給才傳給伺服器的 `--site-url`、`--public-url`，沒給用伺服器的預設值）、`-Java`。
找 Java 的順序：`-Java`、`JAVA_HOME`、`C:\Users\a0987\.jdks\temurin-21`、`PATH` 上的 `java`。

`start.ps1` 把自己啟動的 PID 和埠寫進資料夾的 `server.pid`；`stop.ps1` 只停這個 PID，不用名稱停程序。

## 資料夾（`data\`，不進版控）

| 檔案 | 內容 |
|---|---|
| `keys\server-private.pk8` | 私鑰（secp521r1，PKCS#8 DER）。只留在伺服器，不進版控。支援 POSIX 權限的檔案系統（Linux 容器）上，建立時就是 600，已經存在的每次啟動補設成 600（`server.log` 寫 `KEYFILE perms=600`）；Windows 不支援，略過（寫 `KEYFILE perms skipped`），照樣啟動 |
| `keys\server-public.b64` | 公鑰（X.509 SubjectPublicKeyInfo DER 的 base64，一行）。打包安裝檔時裝進去 |
| `subscriptions.tsv` | 訂閱、授權碼、綁定的安裝識別碼、被取代的安裝識別碼 |
| `outbox\` | 沒有寄信設定時「寄出」的信，一封一個檔（`<時間>-code.txt`、`<時間>-otp.txt`、`<時間>-already.txt`）；真的寄信失敗的信（`<時間>-code-failed.txt`） |
| `downloads\` | 安裝檔。沒有 `--release-url` 時 `/download` 轉到這裡最新的 `Trunifact*.exe` |
| `server.log`、`server.log.1`…、`requests.log`、`requests.log.1`… | 紀錄（見上面「紀錄檔」） |
| `server.out` | 本機用 `start.ps1` 啟動時的主控台輸出 |

第一次啟動時產生金鑰對，之後只讀，重啟不重新產生。刪掉 `keys\` 會換一對新的金鑰對，
已經做好的安裝檔裡的公鑰就驗不過新的金鑰，要重新打包。

## 買家看到的頁面

`/subscribe`（訂閱頁）→ `/checkout`（結帳頁，填 email）→ 按「付款完成（假）」→
`/thanks?t=<token>`（付款完成頁：授權碼、下載按鈕 `<public-url>/download`、瀏覽器警告的說明和說明頁連結）。
付款完成頁的網址只能用付款時產生的 token 打開，只知道訂閱編號打不開。

英文頁（subscription-english）：每一頁的英文版是原路徑前面加 `/en`，例如 `/en/subscribe`、`/en/thanks?t=<token>`；
`/en`、`/en/` 轉到 `/en/subscribe`。英文頁是 `<html lang=en>`，站內連結、表單、轉址都留在 `/en/` 底下
（安裝檔下載 `/download`、截圖 `/download/help/<檔名>` 不加前綴）。不帶前綴的網址永遠是中文，不看瀏覽器語言，不用 cookie。
每一頁在頁首區塊（`<div class=top id=top>`）下面有切換語言的連結 `id=lang-switch`：中文頁顯示 `English`，英文頁顯示 `中文`，
連到同一頁的另一個語言，保留查詢字串；用表單送出才到的頁（例如 email 填錯）連到另一個語言的填 email 頁 `/checkout`。

## 給 Trunifact 的請求（JSON，POST）

| 請求 | 內容 | 成功 | 失敗（403） |
|---|---|---|---|
| `/api/activate/code` | `{"code","install"}` | `{"key":"<JWS>"}` | `bad-code`、`subscription-canceled`、`subscription-past_due` |
| `/api/activate/email/start` | `{"email"}` | `{"ok":true}`（有沒有訂閱都一樣） | 429 `{"error":"too-many-requests","retry_after":N}`（限速） |
| `/api/activate/email/finish` | `{"email","otp","install"}` | `{"key":"<JWS>"}` | `bad-otp`、`subscription-canceled`、`subscription-past_due` |
| `/api/key` | `{"install"}` | `{"key":"<JWS>"}` | `not-activated`、`install-replaced`、`subscription-canceled`、`subscription-past_due` |

- 失敗回 `{"error":"<代碼>"}`；格式不對回 400 `{"error":"bad-request"}`；伺服器出錯回 500 `{"error":"server-error"}`，例外只寫在紀錄（`ERR` 行）。`install` 是 32 個十六進位字。
- 這些請求只在原來的路徑；`/en/api/…` 一律回 404 `{"error":"not-found"}`。
- 金鑰是 JWS compact：標頭 `{"alg":"ES512"}`，內容 `{"sub","install","plan":"early-access","iat","exp"}`，
  簽章是 132 bytes 的 R‖S（`SHA512withECDSAinP1363Format`）。
- 訂閱不是 active 時，啟用請求不綁安裝識別碼，也不取代原來的安裝。
- 一份訂閱只綁一個安裝識別碼；新的啟用成功後，舊的得到 `install-replaced`。同一個授權碼可以重複用。
- 驗證碼：8 個英數字，例如 `K7PX-3MQD`；不分大小寫，連字號可以省略。10 分鐘有效，只能用一次，錯 5 次作廢；同一個 email 再要一次，舊的作廢。
  沒有訂閱的 email 也回 `{"ok":true}`，而且不寫信。

## 管理請求（只在管理埠）

```
POST /admin/ttl?seconds=N                                  金鑰有效期改成 N 秒（重啟後回到啟動參數的值）
POST /admin/status?sub=<id>&status=active|canceled|past_due
GET  /admin/state                                          訂閱、安裝識別碼、最近的金鑰請求
GET  /admin/outbox/latest?kind=code|otp|already            最新的一封授權碼信、驗證碼信或「已經有訂閱」信
```

這些請求兩種模式都有，正式環境也能用（伺服器不分測試或正式）。自測用它們；正式環境的操作用 `/admin/state`（`OPERATIONS.md` 第 5 節）。
`/admin/ttl` 和 `/admin/status` 在正式環境也會改正式的狀態：`/admin/ttl` 改之後發給每一位買家的金鑰有效期，到重啟為止；
`/admin/status` 直接改 `subscriptions.tsv` 裡那份訂閱的狀態，不經過 Paddle。要不要在正式環境關掉這兩個，還沒決定（`docs/tracking.md` W1）。

## 更新付款方式

`GET /billing`：假付款模式回 302 到 `/subscribe`（`/en/billing` 到 `/en/subscribe`）；Paddle 模式回 302 到 Paddle customer portal 的登入頁
（設定檔的 `PORTAL_URL`，通用連結，不帶 token；買家用 email 登入）。app 的「訂閱扣款失敗」頁連到這裡。
`PORTAL_URL` 沒填時 `/billing` 回 503「付款方式的管理頁還沒設定」，附回訂閱頁的連結；訂閱扣款失敗（和暫停、試用）的完成頁
只有在 `PORTAL_URL` 有填時才顯示「更新付款方式」按鈕。

## Paddle 模式

### sandbox 或正式環境（paddle-live F1）

依 `PADDLE_API_KEY` 的開頭（Paddle 官方文件 api-reference/about/authentication）：

| 開頭 | 環境 | API（沒給 `--paddle-api` 時） | client token 要是 | 設定檔（沒給 `--paddle-config` 時） | 結帳視窗 | 頁面 |
|---|---|---|---|---|---|---|
| `pdl_sdbx_` | sandbox | `https://sandbox-api.paddle.com` | `test_` 開頭 | `paddle-sandbox.conf` | `Paddle.Environment.set('sandbox')` | 寫「測試卡不會真的收費」 |
| `pdl_live_` | 正式 | `https://api.paddle.com` | `live_` 開頭 | `paddle-live.conf` | 不呼叫 `Environment.set`（Paddle 預設正式環境） | 不寫 |

其他開頭（例如沒有前綴的舊格式 key），或 client token 和 key 的環境不一致：伺服器不啟動，訊息不含 key。

### 需要的東西

- 環境變數（只有名稱；值不寫進檔案和紀錄）：`PADDLE_API_KEY`（`pdl_sdbx_` 或 `pdl_live_` 開頭）、
  `PADDLE_CLIENT_TOKEN`（給結帳視窗）、`PADDLE_WEBHOOK_SECRET`（通知目的地的 secret，用來驗簽）。
  `start-paddle.ps1` 從憑證檔（預設 repo 根目錄的 `.scratch\paddle-sandbox.env`，不進版控）讀前兩個，
  第三個用 Paddle API 讀，三個都只在啟動 java 的那一刻放進環境變數。
- `paddle-sandbox.conf`：價格 `PRICE_ID`、通知目的地 `NTFSET_ID`、portal 登入頁 `PORTAL_URL`。沒有密鑰。
- `cloudflared`（Cloudflare 的 quick tunnel，不用帳號）。不在 `PATH` 上時用 `-Cloudflared <cloudflared.exe>` 指定。

### 啟動和停止

```powershell
powershell -File license-server\start-paddle.ps1 -Port 18180 -Data <資料夾> [-Cloudflared <cloudflared.exe>]
    [-ReleaseUrl <網址>] [-SiteUrl <網址>] [-PublicUrl <網址>]
powershell -File license-server\stop-paddle.ps1 -Data <同一個資料夾>
```

- `-ReleaseUrl`、`-SiteUrl`、`-PublicUrl`：有給才傳給伺服器的 `--release-url`、`--site-url`、`--public-url`；
  沒有給時用伺服器的預設值（見上面的參數表）。啟動完會印出「伺服器參數：…」（沒有密鑰）。
- 沒有 `-ReleaseUrl`、資料夾的 `downloads\` 也沒有安裝檔時，完成頁沒有下載按鈕，`/download` 回 404，
  但信裡照樣有 `/download` 連結。只在開發時出現；正式環境的 compose 一定有 `RELEASE_URL`。
  本機要測下載時，給 `-ReleaseUrl`，或把旁邊 CompanyofOne repo 的 `tools\installer\build.ps1` 做出的安裝檔複製到 `<資料夾>\downloads\`。
- `cloudflared` 不在 `PATH` 上時，用 `-Cloudflared <cloudflared.exe 的完整路徑>` 指定
  （從 <https://github.com/cloudflare/cloudflared/releases> 下載 `cloudflared-windows-amd64.exe`，不用安裝）。
- 做安裝檔（旁邊 CompanyofOne repo 的 `tools\installer\build.ps1`）要 WiX 3；不在 `PATH` 上時用 `-WixDir <有 candle.exe 和 light.exe 的資料夾>`
  （取得方法見 CompanyofOne repo 的 `tools\installer\README.md`「取得 WiX 3」）。

`start-paddle.ps1` 依序：

1. 開 quick tunnel：`cloudflared tunnel --url http://127.0.0.1:<Port+1>`，從它的紀錄讀出
   `https://<亂數>.trycloudflare.com`。trycloudflare 偶爾限流（429），最多試 6 次。
2. 把通知目的地（`NTFSET_ID`）的網址換成 `<tunnel>/webhooks/paddle` 並啟用。不新建目的地。
3. 啟動 `java LicenseServer.java --mode paddle --port <Port> --webhook-port <Port+1> ...`。
   伺服器啟動時先向 Paddle 查一次全部訂閱（啟動對帳），做完才開訂閱頁的埠。
4. 等公開網址通（`GET` 回 405）。

通知只走 `Port+1`，而且那個埠只開 `/webhooks/paddle`；訂閱頁、app 的請求、管理請求都在 `Port`，不經 tunnel。
PID 寫在 `<資料夾>\paddle.pid`（cloudflared、java 各一行）；`stop-paddle.ps1` 只停這兩個 PID，
再把通知目的地停用（`-KeepDestination` 不停用，馬上要重啟時用）。
通知目的地只有一個，所以**同一時間只能跑一個 Paddle 模式的伺服器**。

其他參數：`-TtlSeconds`、`-OtpSeconds`、`-EnvFile`、`-Config`、`-Java`。
伺服器本身另有 `--paddle-api <網址>`（沒給時依 `PADDLE_API_KEY` 的開頭決定，見上面「sandbox 或正式環境」的表；自測用它指向假的 API）。

### 買家看到的頁面

`/subscribe` → `/checkout`（填 email）→ `POST /start`：伺服器先查這個 email 有沒有有效訂閱
（先看本機，再問 Paddle：`GET /customers?email=` → `GET /subscriptions?customer_id=&price_id=&status=active,past_due,trialing,paused`）。

- 有：不開結帳。已經有訂閱的 email 都看到同一頁（訂閱有效、扣款失敗、排定取消都一樣），頁面說這個 email 已經有訂閱，
  細節（例如到 Paddle 的客戶頁面按『Don't cancel』、更新付款方式）寄到那個信箱。頁面不透露訂閱的狀態。
- 查詢失敗：不開結帳，請買家稍後再試。
- 沒有：開 Paddle 結帳視窗，email 帶入而且鎖住（`allowLogout:false`）。email 先轉小寫、去空白（和 Paddle 一樣）。
  每次都建新的結帳。這時還不存訂單：付款通知到了才寫進 `orders.tsv`。伺服器自己不把沒付款的人的 email 寫進檔案。
- email 最長 254 字，格式不對回 400，錯誤在欄位下面，並和欄位綁在一起（`aria-invalid`、`aria-describedby`）。
- 「下一步：付款」按下後停用，顯示「正在確認…」，只送出一次；按上一頁回來，或過了 30 秒還在這一頁，按鈕恢復。

結帳視窗的語言跟著頁面（subscription-english D7）：`Paddle.Checkout.open` 和 `/pay` 的 `Paddle.Initialize` 傳
`locale:'zh-TW'`（中文頁）或 `locale:'en'`（英文頁）。英文頁付款後跳到 `/en/thanks?t=<token>`。

`GET /pay`（paddle-live F10）：Paddle 的 default payment link 指到這一頁（正式環境設成 `https://trunifact.qilinfish.com/pay`）。
只在 Paddle 模式提供（假付款模式回 404）。頁面載入 Paddle.js，照環境初始化（sandbox 才呼叫 `Environment.set`），不呼叫
`Checkout.open`：網址有 `?_ptxn=txn_…` 時 Paddle.js 自己開結帳視窗（付款連結、Paddle 信裡的「更新付款方式」）。
沒有 `_ptxn` 時顯示一句話和訂閱頁的連結。結帳完成或關閉時只改頁面上的一句話，不轉頁
（`_ptxn` 開的結帳會發出 `checkout.loaded`（2026-12-26 sandbox 實測）；會不會發出完成的事件，官方文件沒有明寫，未確認）。

付款視窗沒有開好時（付款頁和 `/pay` 相同）：開始開啟後 20 秒（`PAY_WAIT_SECONDS`）還沒收到 Paddle 的 `checkout.loaded`，
頁面顯示說明和「再試一次」；Paddle.js 載入失敗或收到 `checkout.error` 時馬上顯示。結帳視窗的遮罩在的時候，說明放在遮罩上面，
不關遮罩：結帳繼續載入，載好後說明自己消失。付款頁的「再試一次」只重新開結帳，不重送 `POST /start`（Paddle.js 還沒載到時，用不同的網址重新載入它）；`/pay` 的是重新載入那一頁。
瀏覽器停用 JavaScript 時，兩頁都說明需要 JavaScript。

付款後到 `/thanks?t=<token>`。token 是結帳編號加 HMAC（金鑰從伺服器私鑰導出，重啟後仍然有效），所以付款前不用存訂單。先顯示「正在確認付款」，在背景每 2 秒問一次 `/thanks/status`，狀態變了才重新載入（停用 JavaScript 時每 2 秒整頁重新整理）；60 秒後還在確認，就多一段「比平常久」的說明。收到驗過簽章的訂閱通知、
訂閱是 active 之後，才顯示授權碼和下載。訂閱第一次變成 active 時寫一封授權碼信到 `outbox\`。

### 通知

- 每個通知驗 `Paddle-Signature`（`ts=<秒>;h1=<HMAC-SHA256(secret, ts + ":" + 原文)>`，時間差 5 秒內），驗不過回 401。
- 只處理 `PRICE_ID` 的通知；別的價格丟掉。`event_id` 是 `ntfsimevt_` 開頭（模擬器）的不進流程。
- 同一個 `event_id` 只處理一次（`seen-events.txt`，重啟後還在）。處理失敗回 500，Paddle 會重送。
- 訂閱的 `updated_at` 比本機記的舊，就不套用（亂序的舊通知不蓋新狀態）。
- 訂閱通知沒有 email：用 `customer_id` 向 `GET /customers/{id}` 查。
- 同一個 email 出現第二份有效訂閱時，紀錄寫 `WARNING second-valid-subscription`（不擋）。

只有 Paddle 狀態是 `active` 才派送金鑰（期末取消到期前仍是 active）。對 app 的錯誤代碼不變：
`canceled` 回 `subscription-canceled`；`past_due` 回 `subscription-past_due`；這一輪不用的 `paused`、`trialing`
萬一出現，也回 `subscription-past_due`。取消後同一個 email 重新訂閱是一份新的訂閱、新的授權碼，舊授權碼得到
`subscription-canceled`。email 驗證碼找這個 email 有效的那一份。

### Paddle 模式多的檔案（在資料夾裡）

| 檔案 | 內容 |
|---|---|
| `orders.tsv` | 付款通知到了的結帳（結帳編號、email、連到的訂閱）。沒付款的結帳不存 |
| `events.log` | 每個驗過簽章的通知一行：收到時間、event_id、類型、訂閱、處理結果 |
| `events\` | `PRICE_ID` 的通知原文 |
| `seen-events.txt` | 處理過的 event_id |
| `paddle.pid`、`cloudflared.log`、`tunnel-url.txt` | 這次啟動的 PID、tunnel 的紀錄和網址 |

`start-paddle.ps1`、`stop-paddle.ps1` 只用在 sandbox（它們向 sandbox API 改通知目的地）。

### Paddle 模式的管理請求（只在管理埠）

正式環境也用：對帳用 `/admin/paddle/sync`，退款時的立刻取消和終止訂閱用 `/admin/paddle/cancel`（`OPERATIONS.md` 第 5、9、13 節）。

```
POST /admin/paddle/cancel?sub=<我方或 Paddle 的訂閱編號>&when=immediately|next_billing_period   向 Paddle 取消；本機狀態等通知回來才改
POST /admin/paddle/sync                                    立刻對帳一次
GET  /admin/paddle/precheck?email=<email>                  只問 Paddle 這個 email 有沒有有效訂閱，回結果和毫秒
```

`/admin/state` 在 Paddle 模式多列出 Paddle 訂閱編號、`updated_at`、排定的變更、結帳、通知計數、最近一次對帳。

## 自測

```powershell
powershell -File license-server\test.ps1            # 用埠 18081，另用 +1 通知、+2 管理埠、+3 假的 Paddle API；另用 +4 假的寄信 API；data\selftest*\（每次先清空）
```

自測扮演瀏覽器和 Trunifact：購買、付款完成頁、下載、三組請求的成功和每一種失敗、
金鑰格式和簽章、訂閱狀態、取代、驗證碼的次數和過期；再重啟伺服器，確認訂閱和金鑰對還在。

英文頁另有連結檢查：每一個英文頁的回應，轉址 `Location`、站內的 `href`、表單 `action`、JS 的 `location.href`
都要以 `/en/` 開頭，連到官網的要是官網的 `/en/` 版，頁面文字（切換連結以外）不能有中文字。例外只有：安裝檔下載
（`/download`、`/download/Trunifact-*.exe`）、截圖（`/download/help/*.png`）、`/api/`、切換語言的連結。
自測印出放行的例外和每一頁的切換連結。

Paddle 模式的自測不連真的 Paddle、不用網路：它開一個假的 Paddle API、自己啟動和停止伺服器，
用本機的 secret 簽通知。涵蓋訂閱頁的擋法、結帳頁、完成頁、驗簽失敗、別的價格、模擬器的通知、
重複、亂序、期末取消、扣款失敗、暫停、立即取消、重新訂閱、email 驗證碼、處理失敗重送、啟動對帳、`/billing`。
最後一行是 `SELFTEST 全部通過` 或失敗的段數。
