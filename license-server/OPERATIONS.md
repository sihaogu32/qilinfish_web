# 訂閱伺服器的操作步驟

規格：CompanyofOne repo 的 `design/features/paddle-live/spec.md`（行為 1、8、10、11、15、16、17、22、23、24）。
部署用的檔案和發版指令（`release.ps1`，上傳安裝檔到 R2）在這個 repo（`qilinfish_web`）的 `license-server/deploy/`。安裝檔在旁邊的 CompanyofOne repo 做（`tools/installer/build.ps1`）。
這份文件提到的東西在哪個 repo：
- 這個 repo：`docs/tracking.md`（TR 和 W 編號的追蹤項目；2026-12-21 從 CompanyofOne 搬來的沿用原來的 TR 編號）、`design/features/subscription-english/`（subscription-english D6）、`design/features/license-security-low/`（L6）。
- CompanyofOne repo：`tools/installer/`、`app/`、paddle-live 的規格和票單（單獨寫的 D 編號、PL6、PL8）、`design/features/paddle-checkout/`（paddle-checkout D8）、`design/features/interface-language/`。

標「上線時驗證（PL8）」的步驟，開賣前不能在本機驗證，第一次在 VPS 上做的時候確認。
2026-12-20 第一次在 VPS 部署。做過而且有紀錄的步驟寫了日期和結果；還標著「上線時驗證（PL8）」的，還沒有做過的紀錄（清單在第 12 節）。

## 目錄

1. 使用者要準備的事
2. 上線部署
3. Paddle 正式環境的設定
4. 私鑰的加密副本
5. 管理請求
6. 發版和通知買家
7. 每日備份
8. 還原和還原演練
9. 退款
10. 兩個分頁產生兩份訂閱
11. 手動刪除一位買家的資料
12. 上線時驗證（PL8）的清單
13. 停止服務或終止訂閱：通知和退款

## 架構

```
買家、Paddle ──► Cloudflare ──► tunnel（官網原本那一個）
                                   │  cloudflared 和 qilinfish-web 共用網路，也在 Docker 網路 qilin-net 上
                                   ▼
                     容器 trunifact（Docker 網路 qilin-net）
                       socat 0.0.0.0:8080 ──► 127.0.0.1:18080 主埠（訂閱頁、結帳、完成頁、/download、app 的請求）
                       socat 0.0.0.0:8081 ──► 127.0.0.1:18081 通知埠（只開 /webhooks/paddle）
                       127.0.0.1:18082 管理埠（不轉出容器）
                       volume trunifact-data ──► /data（狀態、金鑰對）
```

- 伺服器只綁 127.0.0.1。容器的啟動腳本用 socat 把主埠和通知埠轉到容器網路，管理埠不轉。
  容器外連不到管理埠（2026-12-09 本機 Docker 實測：其他容器連 18082、18080 都是連線被拒）。
- 伺服器或任一個 socat 結束時，整個容器結束，由 `restart: unless-stopped` 重啟。
- 主機上不開任何埠（compose 沒有 `ports:`）。**不要加 `ports:`**：結帳的次數限制用 `CF-Connecting-IP` 標頭認來源，
  只有在只有 cloudflared 連得到容器時，這個標頭才可信。開了主機埠，任何人都能直接連進來、自己填這個標頭，繞過限制。

---

## 1. 使用者要準備的事

1. Paddle 正式帳號，通過帳號驗證和網域核准（`trunifact.qilinfish.com` 和 `qilinfish.com` 都送審，D2）。
2. Paddle 正式環境的商品、價格、通知目的地、API key、client-side token（第 3 節）。
3. Cloudflare：
   1. Email Sending 付費方案，寄件網域 `qilinfish.com`，寄件人 `qilinfish@qilinfish.com`（D7、D11）。帳號 ID 和 API token。
   2. 兩個 R2 貯體：安裝檔的**公開**貯體（自訂網域 `download.qilinfish.com`，D8、D9）、備份的**不公開**貯體（D20）。
   3. 兩組 R2 API token：一組只能讀寫安裝檔的貯體（在自己的電腦用，發版，填在 `license-server\deploy\release.env`），一組只能讀寫備份的貯體（放在 VPS，備份）。
   4. 子網域 `trunifact.qilinfish.com` 接到官網原本的 tunnel（第 2 節第 9 步）。
4. 法定名稱（官網三頁用，D22）。
5. 備份的密語（`BACKUP_PASSPHRASE`）：長的隨機字串。另外抄一份存在 VPS 以外，否則備份解不開。
6. 私鑰副本的密語：和備份的密語不同。保管私鑰的加密副本（第 4 節），存在 VPS 以外的兩個地方（D5、D20）。
7. 用真的卡付款一次（第 2 節第 13 步）。

---

## 2. 上線部署

在 VPS（Contabo，帳號 `sihaogu`）上做。連線方式看 `qilinfish_web` repo 的 `DEPLOY.md`「連進伺服器」（人用的金鑰）。
部署金鑰不能做下面的第一次部署（填密鑰檔、設定檔、`key-out/`）。第一次啟動之後，它可以做四件事（`DEPLOY.md`「部署動作」，2026-12-20 加）：
`ls-status` 看容器狀態、`ls-check` 量主埠和管理埠的狀態碼、`ls-logs` 看不含客戶資料的紀錄、`ls-deploy` 更新程式並重建容器。

1. **確認官網的 Docker 網路名稱。**
   ```bash
   docker network ls | grep qilin
   ```
   預期 `qilinfish_web_qilin-net`。不一樣時，第 4 步的 `.env` 寫實際的名稱。
   2026-12-20：這個指令的輸出沒有記下來；經 tunnel 量的第 10 步七個網址全部符合（第 9 步的紀錄），cloudflared 連得到容器的 8080 和 8081。

2. **在 VPS 取得程式。** 程式在官網的 repo `~/qilinfish_web` 裡（取得方式看 `DEPLOY.md`「部署到伺服器」）。在 VPS：
   ```bash
   cd ~/qilinfish_web && git pull --ff-only
   ```
   本機的 `license-server\data\`（本機測試的資料和金鑰）不進版控，不會到 VPS。不要另外放上去。

3. **填密鑰檔。** 在 VPS：
   ```bash
   cd ~/qilinfish_web/license-server/deploy
   cp server.env.example server.env && cp backup.env.example backup.env
   chmod 600 server.env backup.env
   nano server.env    # PADDLE_API_KEY、PADDLE_CLIENT_TOKEN、PADDLE_WEBHOOK_SECRET、CF_ACCOUNT_ID、CF_EMAIL_API_TOKEN
   nano backup.env    # R2_ENDPOINT、R2_BACKUP_BUCKET、R2_ACCESS_KEY_ID、R2_SECRET_ACCESS_KEY、BACKUP_PASSPHRASE
   ```
   值不貼進聊天、紀錄、截圖。這兩個檔不進版控（`deploy/.gitignore`）。

4. **填不是密鑰的設定。**
   ```bash
   cp paddle-live.conf.example paddle-live.conf && nano paddle-live.conf   # PRICE_ID、NTFSET_ID、PORTAL_URL（第 3 節）
   cp dot-env.example .env && nano .env                                     # RELEASE_URL（第 6 節）、WEB_NETWORK（第 1 步）
   mkdir -p key-out && chmod 700 key-out && sudo chown 10001:10001 key-out  # 容器裡的使用者 uid 是 10001。先 chmod 再 chown：擁有者換掉之後，自己就不能改權限了
   ```

5. **建映像。**
   ```bash
   docker compose build
   ```

6. **第一次啟動，產生金鑰對。** volume `trunifact-data` 是新的時候，伺服器第一次啟動會產生金鑰對（secp521r1）。
   ```bash
   docker compose up -d
   docker compose logs --tail=30 trunifact   # 看到 KEYPAIR generated、SYNC ... startup、START mode=paddle
   ```
   換 VPS、或要沿用已經有的私鑰時，先做第 4 節「放回私鑰」，再啟動。私鑰不見時，已經發出去的每一個安裝檔都驗不過新的金鑰。

7. **做私鑰的加密副本。** 照第 4 節做。開賣前一定要做完。

8. **把公鑰拿回自己的電腦，做正式版安裝檔。** 公鑰不是密鑰。安裝檔在 CompanyofOne repo 做，下面的指令在 CompanyofOne repo 的根目錄執行。
   上傳安裝檔不在 CompanyofOne：在這個 repo 用 `license-server\deploy\release.ps1`（第 6 節第 3 步）。
   ```powershell
   mkdir $env:USERPROFILE\trunifact-live\keys
   ssh -i $env:USERPROFILE\.ssh\id_ed25519_contabo CONTABO "docker exec trunifact cat /data/keys/server-public.b64" | Out-File -Encoding ascii $env:USERPROFILE\trunifact-live\keys\server-public.b64
   powershell -NoProfile -ExecutionPolicy Bypass -File tools\installer\build.ps1 -ServerUrl https://trunifact.qilinfish.com -ServerData $env:USERPROFILE\trunifact-live
   ```
   `-ServerData` 的資料夾裡只有公鑰。不要用本機測試的 `qilinfish_web\license-server\data`（那是另一把金鑰）。
   `build.ps1` 會比對 jar 裡的公鑰和這個檔案相同。上線時驗證（PL8）。
   接著照第 6 節第 3 到 5 步：在這個 repo 上傳到 R2，把 `.env` 的 `RELEASE_URL` 改成印出的網址，`docker compose up -d`。

9. **在 Cloudflare 儀表板加 tunnel 的路由。** 官網的 tunnel 是儀表板管理的。2026-12-20 兩筆已經加好（第 1 小步的紀錄），不要再加一次。
   1. Zero Trust → Networks → Tunnels → 官網的 tunnel → Public Hostname → Add a public hostname。
      2026-12-20 的儀表板是新版：Tunnels → `qilinfish-web` →「路由」→「新增路由」→「已發佈的應用程式」。服務 URL 要連 `http://` 一起寫（`http://trunifact:8081`、`http://trunifact:8080`）。「路由」分頁的清單每一列左邊有拖曳的把手（沒有試過調整順序；新增的兩筆照加入的先後排好了）。兩筆已經加好，第 10 步的七個網址同一天量過，全部符合。
   2. 第一筆：Subdomain `trunifact`，Domain `qilinfish.com`，Path `^/webhooks/paddle$`，Service `HTTP`，URL `trunifact:8081`。
   3. 第二筆：Subdomain `trunifact`，Domain `qilinfish.com`，Path 空白，Service `HTTP`，URL `trunifact:8080`。
   4. 確認有 Path 的那一筆排在前面（規則由上往下比對）。2026-12-20：照加入的先後排好了，有 Path 的在前面。能不能用拖曳的把手調整順序：沒有試過。
   5. 不要加指向 `18082`、`18080`、`18081` 的路由。管理埠在容器外本來就連不到。
   規則的對照寫法：`deploy/tunnel-ingress.example.yml`。

10. **檢查對外。** 從自己的電腦：
    ```powershell
    curl.exe -s -o NUL -w "%{http_code}`n" https://trunifact.qilinfish.com/subscribe          # 200
    curl.exe -s -o NUL -w "%{http_code}`n" https://trunifact.qilinfish.com/en/subscribe       # 200（英文頁）
    curl.exe -s -o NUL -w "%{http_code}`n" https://trunifact.qilinfish.com/admin/state        # 404
    curl.exe -s -o NUL -w "%{http_code}`n" -X POST https://trunifact.qilinfish.com/webhooks/paddle   # 401（沒有簽章）
    curl.exe -s -o NUL -w "%{http_code}`n" https://trunifact.qilinfish.com/pay                # 200（default payment link 的那一頁）
    curl.exe -s -o NUL -w "%{http_code}`n" https://trunifact.qilinfish.com/nothing            # 404
    curl.exe -s -D - -o NUL https://trunifact.qilinfish.com/download                          # 302，Location 是 RELEASE_URL
    ```
    在 VPS：`docker exec trunifact curl -s -o /dev/null -w '%{http_code}\n' http://127.0.0.1:18082/admin/state` → 200。
    不登入的做法：`qilinfish-vps.ps1 ls-check`（`DEPLOY.md`「部署動作」）。
    2026-12-20 量過：七個網址全部符合（第 9 步的紀錄）；`ls-check` 印出 `admin-state 200`（`DEPLOY.md`「部署動作」的紀錄）。
    這些只量狀態碼：`/download` 轉到的 `RELEASE_URL` 2026-12-20 連不上；`/pay` 還沒設成 Paddle 的 default payment link（TR187）。

11. **Paddle 通知目的地。** 把正式環境的通知目的地網址設成 `https://trunifact.qilinfish.com/webhooks/paddle`，
    從 Paddle 送一則測試通知。伺服器紀錄出現 `EVENT ... drop-simulation`（模擬器的通知不進流程）就代表通了。
    ```bash
    docker compose logs --tail=20 trunifact | grep EVENT
    ```
    上線時驗證（PL8）。

12. **排每日備份。** 照第 7 節。

13. **真卡驗證。** 照 Paddle 官方 go-live checklist 的 "Test and go live"：用 100% 折扣碼或真的付 US$5，
    走完規格的展示方式（訂閱頁 → 結帳 → 完成頁 → 信 → 下載 → 安裝 → 啟用）。接著照第 9 節取消並退款，最後封存折扣碼。
    上線時驗證（PL8）。

### 改設定或更新伺服器

- 改 `server.env`、`.env`、`paddle-live.conf`：`docker compose up -d`（compose 發現設定變了會重建容器）。
  `docker compose restart` 不會重讀 env 檔。
- 更新 `LicenseServer.java`：重新取得程式（第 2 步的 `git pull`），`docker compose build && docker compose up -d`。
  不登入的做法：在自己的電腦跑 `qilinfish-vps.ps1 ls-deploy`，做的是同樣三個指令。
- 重建容器時，記憶體裡的驗證碼會不見（買家要重新要一次），訂閱和金鑰在 volume 裡不受影響。
- 官網的 compose 整個 `down` 再 `up` 時，網路 `qilin-net` 會重建，這個容器也要 `docker compose up -d --force-recreate` 重新接上。

### 紀錄檔和磁碟用量

伺服器在 volume 的 `/data` 寫兩種紀錄，大小由伺服器自己控制，compose 不用設定：

| 檔案 | 內容 | 上限 |
|---|---|---|
| `server.log`、`server.log.1` 到 `.19` | 重要的事：啟用、換電腦、訂閱、付款通知、寄信、對帳、管理（包括 ADMIN-REQ）、啟動、警告 | 50 MB × 20 檔，共 1 GB |
| `requests.log`、`requests.log.1` 到 `.39` | 其他：一般請求（REQ）、換金鑰（KEY）、打錯和限速、下載和說明頁、結帳和查 Paddle（PRECHECK、CHECKOUT、PADDLE-API）、驗簽失敗、處理請求時的錯誤（ERR） | 50 MB × 40 檔，共 2 GB |

- 換檔：`server.log` 滿 50 MB 時改名成 `server.log.1`，原本的 `.1` 改成 `.2`，依此類推；編號越大越舊，超過上限的最舊一個檔刪掉。`requests.log` 相同。
- 一行最多 2,000 字，超過的截掉。
- 兩種紀錄合計最多 3 GB。主機磁碟共 72 GB，可用 31 GB（2026-12-17 查）。還原時搬開的 `pre-restore-<時間>/`（第 8 節）另外佔空間，最多再 3 GB 的紀錄。
- 看用量：
  ```bash
  docker exec trunifact sh -c 'du -ch /data/server.log* /data/requests.log* | tail -1; df -h /data'
  ```
- 每日備份包含 `server.log*`，不含 `requests.log*`（第 7 節）。

---

## 3. Paddle 正式環境的設定

sandbox 和正式環境是兩個獨立的帳號，什麼都不共用，全部要在正式環境重建（Paddle go-live checklist）。
清單對應 sandbox 的 paddle-checkout D8（一個商品、一個價格、一個通知目的地），多了正式環境才有的項目。
選單名稱照 Paddle 官方文件。第 1 到 5 項 2026-12-20 已經在正式環境建好（TR187）；第 6、8 項還沒設（見各列）；其他項目儀表板實際的位置上線時驗證（PL8）。

| # | 項目 | 內容 | 填到哪裡 |
|---|---|---|---|
| 1 | 商品 | 名稱 `Trunifact`（產品名稱；Early Access 是方案，不寫進商品名稱）。稅務類別 Standard digital goods | — |
| 2 | 價格 | 名稱 `Early Access`（方案）。US$5／月，自動續訂。Sales tax 選依買家所在地（location，使用者 2026-12-20 決定；sandbox 測的也是它）。Maximum quantity 改成 `1`：買家在結帳視窗可以自己改數量，伺服器不讀數量，上限是唯一的擋法。不設各國價格、不開試用 | `paddle-live.conf` 的 `PRICE_ID` |
| 2a | 幣別 | My account › Settings › Currencies：Balance currency 是 USD，Active conversions 是 0（不自動換算成當地幣別，買家一律看到 US$5）。2026-12-20 新帳號的畫面就是這樣，沒有改 | — |
| 3 | 通知目的地 | 網址 `https://trunifact.qilinfish.com/webhooks/paddle`；類型 Webhook，Usage type `Platform`；事件勾 `All`（使用者 2026-12-20 決定）。伺服器只用 `subscription.*` 和 `transaction.*`，其他類別收到後丟掉、不存原文（`docs/tracking.md` TR186）。sandbox 那一個訂的是 `subscription.*`、`transaction.*`、`customer.created`、`customer.updated` | `paddle-live.conf` 的 `NTFSET_ID`；它的 secret key 填 `server.env` 的 `PADDLE_WEBHOOK_SECRET` |
| 4 | API key | 正式 key 是 `pdl_live_apikey_` 開頭。伺服器依開頭接正式環境（`https://api.paddle.com`）。建立時勾 Rotatable。權限只給伺服器用到的三個：`customer.read`、`subscription.read`、`subscription.write`。key 最長一年到期，到期後訂閱頁查不了訂閱、新訂閱的通知處理失敗，沒有任何提醒（`docs/tracking.md` TR186）。**2026-12-20 建的這一把在 2027-12-20 到期**，到期前要換新的並改 `server.env` | `server.env` 的 `PADDLE_API_KEY` |
| 5 | client-side token | `live_` 開頭 | `server.env` 的 `PADDLE_CLIENT_TOKEN` |
| 6 | customer portal 登入頁 | 正式環境的通用連結。2026-12-20 還是空的，`/billing` 回 503「付款方式的管理頁還沒設定」（TR187；`LicenseServer.java` 的 `billing()`）。有第一位買家後填 | `paddle-live.conf` 的 `PORTAL_URL` |
| 7 | 網域核准 | `trunifact.qilinfish.com`、`qilinfish.com` | — |
| 8 | default payment link | 設成 `https://trunifact.qilinfish.com/pay`（伺服器的 `GET /pay`：載入 Paddle.js，網址帶 `_ptxn` 時 Paddle.js 自己開結帳）。正式環境沒有它就不能建立交易；扣款失敗信的「更新付款方式」也用它。`trunifact.qilinfish.com` 核准之後才能設。tunnel 要放行 `/pay`（第 2 節第 9 步的第二筆路由把 `/webhooks/paddle` 以外的路徑都送到主埠，`/pay` 包含在內）。2026-12-20 還沒設：Paddle 審查通過後設（TR187）。上線時驗證（PL8） | Paddle 的 Checkout settings |
| 9 | 付款方式、稅務、結算幣別、撥款資料 | 照 go-live checklist | — |
| 10 | 測試用的 100% 折扣碼 | 真卡驗證後封存 | — |

---

## 4. 私鑰的加密副本

私鑰是 `/data/keys/server-private.pk8`。它不在每日備份裡（D5），開賣前做一次加密副本，交給使用者保管。
私鑰不變，就不用再做。助理和隊友不把它上傳到任何地方（D20）。

### 做副本

1. 在 VPS：
   ```bash
   cd ~/qilinfish_web/license-server/deploy
   docker compose --profile tools run --rm keycopy make
   ```
   輸入兩次密語（至少 16 個字元，不顯示）。腳本把私鑰、公鑰和 SHA256SUMS 打包，用 openssl（AES-256-CBC，PBKDF2 600,000 次）
   加密成一個檔：`key-out/trunifact-key-<日期>.enc`。做完立刻解密一次，比對私鑰相同。它印出私鑰的 SHA-256，抄下來。
   這個容器沒有網路（`network_mode: none`）。
2. 在自己的電腦，把檔案拿下來：
   ```powershell
   scp -i $env:USERPROFILE\.ssh\id_ed25519_contabo CONTABO:~/qilinfish_web/license-server/deploy/key-out/trunifact-key-<日期>.enc .
   Get-FileHash .\trunifact-key-<日期>.enc
   ```
3. 存在 VPS 以外的**兩個**地方（例如密碼管理器的附件和一個隨身碟）。密語另外保管，不和檔案放在一起。
4. 刪掉 VPS 上的那一份：
   ```bash
   shred -u ~/qilinfish_web/license-server/deploy/key-out/trunifact-key-<日期>.enc
   ```

### 放回私鑰（換 VPS、volume 不見）

1. 伺服器不能先啟動（啟動就會產生新的金鑰對）。volume 是新的時：
   ```bash
   docker compose stop trunifact      # 已經啟動過就先停
   ```
   如果已經產生了新的金鑰對，先把 volume 裡的 `keys/` 移開（第 11 節的指令進到 volume），再放回。
2. 把副本放到 `~/qilinfish_web/license-server/deploy/key-out/`，然後：
   ```bash
   docker compose --profile tools run --rm keycopy restore /out/trunifact-key-<日期>.enc
   ```
   `/data/keys/server-private.pk8` 已經存在時，腳本停止、不覆蓋。密語錯時停止，不寫任何檔案。
3. 比對印出的 SHA-256 和當初抄下來的相同。接著還原狀態（第 8 節），再啟動。

2026-12-09 本機實測（只用測試產生的金鑰對）：做副本 704 bytes；放回到空的 volume 後私鑰 SHA-256 相同；
密語錯、已有私鑰、同一天再做一次、沒有終端機又沒有密語，都停止並回 1。

---

## 5. 管理請求

管理埠只在容器裡的 127.0.0.1 連得到。從 VPS：

```bash
docker exec trunifact curl -s http://127.0.0.1:18082/admin/state                     # 訂閱、安裝識別碼、對帳結果
docker exec trunifact curl -s -X POST http://127.0.0.1:18082/admin/paddle/sync       # 立刻對帳一次
docker exec trunifact curl -s -X POST 'http://127.0.0.1:18082/admin/paddle/cancel?sub=<訂閱編號>&when=immediately'
```

`/admin/state` 的回應有買家的 email 和授權碼。不要貼進聊天或截圖。
主埠的 `/admin/` 一律 404（D13）。

管理埠只收本機工具直接送的請求：`Host` 要是 `127.0.0.1:<管理埠>` 或 `localhost:<管理埠>`，不能帶 `Origin`，
`Sec-Fetch-Site` 不能是 `cross-site` 或 `same-site`。不符合就回 403 `{"error":"forbidden"}`，不執行，
並在 `requests.log` 寫一行 `ADMIN-DENY <method> <path>`。上面的 `docker exec … curl http://127.0.0.1:18082/…` 照常能用；
用別的主機名稱連就會被擋。

---

## 6. 發版和通知買家

第 1、2 步在 CompanyofOne repo 做（做安裝檔）；第 3 步起在這個 repo 和 VPS 做（上傳和發行）。

1. 在 CompanyofOne repo 改 `app\pom.xml` 的版本、提交（CompanyofOne 的 `tools\installer\README.md`「發版與重裝」）。
2. 在 CompanyofOne repo 做正式版安裝檔（第 2 節第 8 步的 `build.ps1` 指令，`-ServerUrl` 和 `-ServerData` 都要給）。
3. 上傳到 R2。在自己的電腦、這個 repo（`qilinfish_web`）的根目錄。第一次先填帳密檔（安裝檔貯體的 token，第 1 節第 3 項）：
   ```powershell
   Copy-Item license-server\deploy\release.env.example license-server\deploy\release.env
   notepad license-server\deploy\release.env     # R2_ENDPOINT、R2_BUCKET、R2_ACCESS_KEY_ID、R2_SECRET_ACCESS_KEY
   ```
   值不貼進聊天、紀錄、截圖。`release.env` 不進版控（`deploy/.gitignore`）。之後每次發版只要：
   ```powershell
   powershell -NoProfile -ExecutionPolicy Bypass -File license-server\deploy\release.ps1
   ```
   - 沒有給 `-Exe <安裝檔>` 時，上傳和這個 repo 放在同一個資料夾的 CompanyofOne repo 裡，`app\target\installer\out` 最新的 `Trunifact-*.exe`。
   - `-DryRun`：只檢查帳密有沒有填、檔案和檔名，不連網路。
   - `release.env` 沒有寫（或留空）的名稱，才用這個視窗裡同名的環境變數。帳密不放在指令列。
   - 同名的物件已經存在時回 2，什麼都不上傳。這時升版本號、重做。
   - 成功時印出 `公開網址：https://download.qilinfish.com/Trunifact-<版本>.exe`。
4. 用瀏覽器打開那個網址，下載，`Get-FileHash` 比對 release.ps1 印出的 SHA-256。上線時驗證（PL8）。
5. 在 VPS 把 `deploy/.env` 的 `RELEASE_URL` 改成那個網址，`docker compose up -d`。
   檢查：`curl.exe -s -D - -o NUL https://trunifact.qilinfish.com/download` 的 `Location` 是新網址。
6. 舊版的檔案留在 R2，不刪（已經下載的連結和信裡的連結都只指向 `/download`，舊檔不再被連到）。
7. 寄信通知買家（D15）：
   1. 列出收件人（訂閱是 active 或 past_due 的 email）：
      ```bash
      docker exec trunifact awk -F'\t' '$5=="active"||$5=="past_due"{print $2}' /data/subscriptions.tsv | sort -u
      ```
   2. 用 `qilinfish@qilinfish.com` 寄。收件人全部放**密件副本**，不要讓買家看到彼此的 email。寄信的工具：上線時驗證（PL8）。
   3. 信的內容（範本）。信一律用英文，和伺服器寄的兩封信相同（subscription-english D6）：
      ```
      Subject: Trunifact <version> is ready to download

      A new version of Trunifact, <version>, is available. What changed: <one to three lines>.
      Download: https://trunifact.qilinfish.com/download
      Close Trunifact before you install. Install over the old version. Your compiled information and settings stay, and you do not need to activate again.
      If your browser shows a warning, follow the steps on this page: https://trunifact.qilinfish.com/en/download/help
      ```
   4. Trunifact 開著的時候安裝新版會怎樣：上線時驗證（PL8）。

---

## 7. 每日備份

`deploy/backup.sh` 在訂閱伺服器的映像裡執行，讀 `backup.env`。

做的事：
1. 逐檔複製 `/data`。**不含**私鑰 `keys/server-private.pk8`（第 4 節另外保管）、`downloads/`、`pre-restore-*/`、
   `requests.log` 和它的全部編號檔（一般請求的紀錄，不備份）。
   包含：`subscriptions.tsv`、`orders.tsv`、`seen-events.txt`、`events.log`、`events/`、`outbox/`、`server.log` 和它的全部編號檔、`keys/server-public.b64`（還原時用來確認私鑰是同一把）。
   - 備份時伺服器照常執行，`server.log` 可能剛好換檔（第 2 節「紀錄檔和磁碟用量」）。腳本複製 `server.log*` 這一組的前後，比對每個檔名對到的檔案；
     不同就代表複製途中換檔了（包括檔案在複製時不見），整組重新複製，最多 3 次。所以換檔前的內容都在備份裡，只是換了編號。
   - 極限：複製完之後才寫進去的行，在下一次的備份裡。連續 3 次都碰上換檔時，這一次備份失敗（回 1）。
     其他檔案複製失敗、或 `server.log*` 沒有換檔卻複製失敗（例如暫存空間不夠），整次備份失敗。
   - 暫存資料夾在容器的 `/tmp`（tmpfs，佔記憶體）。`server.log*` 最多 1 GB，最壞時複製和打包要 1 GB 以上的記憶體。
2. 每個檔的 SHA-256 寫進 `SHA256SUMS`，一起打包（tar.gz）。備份裡還有清單 `MANIFEST`（物件名稱和建立時間，也算進 `SHA256SUMS`；還原時用，第 8 節）。
3. openssl 加密（AES-256-CBC，PBKDF2 600,000 次，密語 `BACKUP_PASSPHRASE` 從環境變數讀）。
4. 在本機解密一次，確認打得開。
5. 上傳 `trunifact/trunifact-state-<UTC 時間>.tar.gz.enc` 和 `<同名>.sha256` 到 `R2_BACKUP_BUCKET`，再確認 R2 上的大小。

任何一步失敗：回 1，暫存檔刪掉；加密檔已經上傳而 `.sha256` 沒上傳時，刪掉已上傳的加密檔。密語和 R2 帳密不出現在指令列和輸出。

為什麼這樣檢查完整性：`openssl enc` 不支援有驗證的模式（GCM），CBC 本身不會發現檔案被改。所以有三層：
下載後先比對 `.sha256`；解密後 gzip 的 CRC；解包後逐檔比對 `SHA256SUMS`（在加密檔裡面，不知道密語的人改不了）。
2026-12-09 實測：改加密檔一個 byte → `.sha256` 不符而停止；連 `.sha256` 一起換掉 → gzip 的 CRC 錯誤而停止。

### 排程

1. 先手動跑一次：
   ```bash
   cd ~/qilinfish_web/license-server/deploy && docker compose --profile tools run --rm -T backup
   ```
   最後一行是 `備份完成：<貯體>/trunifact/trunifact-state-....tar.gz.enc，N 個檔案，加密檔 N bytes，SHA-256 ...`。
2. 加進 cron（`crontab -e`），每天 03:15（VPS 的時區）：
   ```cron
   15 3 * * * cd /home/sihaogu/qilinfish_web/license-server/deploy && /usr/bin/docker compose --profile tools run --rm -T backup >> /home/sihaogu/qilinfish_web/license-server/backup.log 2>&1
   ```
   `docker` 的路徑用 `command -v docker` 確認。上線時驗證（PL8）。
3. 在 R2 的備份貯體設生命週期規則：前綴 `trunifact/` 的物件 **14 天**後刪除（讓第 11 節的刪除請求能在 30 天內完成）。上線時驗證（PL8）。
4. 每週看一次 `~/qilinfish_web/license-server/backup.log` 的最後幾行。失敗時沒有自動通知（外部監控沒有決定，D6）。

2026-12-09 本機實測（Docker，假的 S3 端點，驗 SigV4 簽章）：伺服器執行中備份成功，4 個檔、加密檔 1,648 bytes、0 秒。
貯體回 500、端點連不到、R2 密鑰錯、沒有密語、`.sha256` 上傳失敗：都回 1，暫存資料夾是空的，貯體裡沒有留下物件。

2026-12-17 本機實測（Docker，假資料，假的 S3 端點，用包了一層的 `cp` 模擬換檔）：有 `requests.log`、`.1`、`.2` 時，備份裡沒有它們，`server.log`、`.1`、`.2` 都在。
複製 `server.log.1` 途中換檔、複製 `server.log.2` 時它不見：都重新複製一次後成功，備份裡是換檔後的 `server.log` 到 `.3`，換檔前的每一行都在。
（修改前的腳本碰上檔案不見時，整次備份失敗。）連續 3 次換檔、`subscriptions.tsv` 複製失敗、`server.log.1` 沒換檔卻複製失敗：都回 1，貯體裡沒有多出物件。

---

## 8. 還原和還原演練

開賣前在 VPS 上實際還原一次（規格行為 17）。之後狀態檔壞掉或不見時照同樣的步驟做。

### 還原

1. 停伺服器（伺服器把狀態放在記憶體，執行中還原的檔案會被它蓋掉）：
   ```bash
   cd ~/qilinfish_web/license-server/deploy && docker compose stop trunifact
   ```
2. 確認私鑰在 volume 裡。不在時先做第 4 節「放回私鑰」。`restore.sh` 沒有私鑰時會停止。
3. 還原最新的一份（或指定物件名稱）：
   ```bash
   docker compose --profile tools run --rm -T restore latest
   docker compose --profile tools run --rm -T restore trunifact-state-20261209T031500Z.tar.gz.enc
   ```
   腳本：下載 → 比對 `.sha256` → 解密（密語錯時停止，不留下解出來的檔）→ 解包 → 逐檔比對 → 比對清單 `MANIFEST` →
   確認備份裡的公鑰和 volume 的相同 → 印出建立時間，等你輸入 `yes` →
   把 volume 現在的狀態搬到 `/data/pre-restore-<時間>/`（不刪）→ 放進備份的狀態。放到一半失敗就搬回去。
   - 清單（L6）：每一份備份裡有 `MANIFEST`，記物件名稱（`object=`）和建立時間（`created=`）。沒有 `MANIFEST`、
     物件名稱和下載的不同（有人把別份備份換了名字放進貯體）、或時間格式不對：停止，`/data` 不改，回 1。
     **這一版之前做的備份沒有 `MANIFEST`，不能還原。** 換上這一版之後，等第二天的排程備份做好，或手動做一次
     （`docker compose --profile tools run --rm -T backup`），貯體裡才有能還原的備份。
   - 確認：腳本印出三行，然後等你輸入：
     ```
     這份備份建立於 2026-12-17 03:15:02 UTC，距今 1 天 2 小時 5 分。
     貯體裡最新的備份應該是昨天 03:15 前後的。建立時間比你預期的舊，就不要繼續。
     要用這份備份蓋掉 /data 嗎？輸入 yes 繼續：
     ```
     建立時間和你要還原的那一份相同才輸入 `yes`，按 Enter。`latest` 卻比昨天 03:15 舊很多，代表較新的備份不見了
     （被刪掉，或那幾天的排程備份失敗）：不要繼續，先看貯體裡有哪些備份，和 `backup.log`（第 7 節「排程」第 4 步）。輸入 `yes` 以外的字、或直接按 Enter：
     停止，`/data` 不改，回 1。不要用管線送 `yes` 進去（例如 `echo yes |`）：那樣沒看到建立時間就確認了。
   - 每天排程的備份（第 7 節）不需要輸入，不受影響。
   - `keys/`、`downloads/`、舊的 `pre-restore-*/` 以外的東西都搬開，**包括 `requests.log*`**。備份裡沒有 `requests.log*`，
     所以還原後 `/data` 沒有 `requests.log`，伺服器啟動後寫一個新的；還原前的一般請求紀錄只在 `pre-restore-<時間>/` 裡。
   - 還原後的檔案權限是 600（解包時套用腳本的 umask），擁有者不變。伺服器照常讀寫。
4. 啟動、看紀錄：
   ```bash
   docker compose up -d && docker compose logs --tail=40 trunifact | grep -E 'LOAD|SYNC|PADDLE-SUB|MAIL|START'
   ```
   啟動時會向 Paddle 對帳。`SYNC ... created=N`：N 份訂閱是備份之後才有的，伺服器給了新的授權碼並寄了信（下面第 6 步）。
5. 確認原來啟用的電腦還拿得到使用憑證：在 `/admin/state` 找一份 `install` 有值的訂閱，用它的安裝識別碼請求：
   ```bash
   docker exec trunifact curl -s -o /dev/null -w '%{http_code}\n' -H 'Content-Type: application/json' -d '{"install":"<安裝識別碼>"}' http://127.0.0.1:18080/api/key   # 200
   ```
6. **寫信向受影響的買家說明（D21，`docs/tracking.md` TR163）。** 伺服器分不出「停機時有人付款」和「還原了舊備份」，
   所以會寄出沒有說明的新授權碼信。受影響的有兩種買家：
   1. **備份之後才訂閱的買家**：收到第二封授權碼信，碼和第一封不同；第一封的碼已經不能用；已經啟用的電腦會顯示「這台電腦還沒啟用」。
      找法：第 4 步紀錄裡 `PADDLE-SUB created` 那幾行的 email。
   2. **備份之後才換電腦的買家**：新電腦會顯示「這台電腦還沒啟用」，舊電腦又能用，直到他在新電腦重新啟用。
      找法：`/data/pre-restore-<時間>/` 裡 `server.log` 和它的全部編號檔（`server.log.1` 到 `.19`），時間晚於備份檔名時間的 `ACTIVATE` 行
      （每一行開頭是 UTC 時間；訂閱編號對到 `/admin/state` 的 email）：
      ```bash
      docker exec trunifact sh -c 'grep -h " ACTIVATE " /data/pre-restore-<時間>/server.log* | sort'
      ```
   狀態檔整個不見、沒有備份可以還原時，每一位買家都會收到新的授權碼信，全部都要寫。
   信的內容（範本）。信一律用英文（subscription-english D6）。Trunifact 的介面語言在設定頁選，預設英文（CompanyofOne interface-language，2026-12-15 驗收），
   所以信裡先引用英文介面的訊息，再附中文介面的訊息（CompanyofOne `app/src/main/resources/ui/zh-en/license.txt` 第 7 行的兩種語言）：
   ```
   Subject: About your Trunifact license code

   We restored our subscription server from a backup on <date>. Because of this, you have just received a new license code email.
   Use the license code in the new email. The license code in the earlier email does not work any more.
   If Trunifact shows "This computer is not activated yet." (「這台電腦還沒啟用」 in the Chinese interface), paste the new license code, or get a verification code at the email address of your subscription. Then you can continue to use Trunifact.
   Your subscription and your payments did not change. We are sorry for the trouble.
   ```
   寄法同第 6 節第 7 步（密件副本）。上線時驗證（PL8）。
7. 確認沒問題後，刪掉 `pre-restore-<時間>/`（裡面有買家的資料，第 11 節；也有還原前的 `server.log*` 和 `requests.log*`，最多 3 GB）：
   ```bash
   docker run --rm -v trunifact-data:/data --entrypoint sh trunifact-server:latest -c 'rm -rf /data/pre-restore-<時間>'
   ```

### 還原演練（開賣前一次）

用另一個 volume，不碰正式的資料：

```bash
cd ~/qilinfish_web/license-server/deploy
docker volume create trunifact-drill
# 1. 把私鑰放進演練用的 volume（用第 4 節的副本）
docker run --rm -it -v trunifact-drill:/data -v "$PWD/key-out:/out" --network none --entrypoint /app/key-copy.sh trunifact-server:latest restore /out/trunifact-key-<日期>.enc
# 2. 還原最新的備份到演練用的 volume。要有 -i：腳本印出建立時間後，你看過再輸入 yes（見上面「還原」第 3 步）
docker run --rm -i --env-file backup.env -v trunifact-drill:/data --entrypoint /app/restore.sh trunifact-server:latest latest
# 3. 用假付款模式起一個不接 tunnel 的伺服器，確認狀態讀得到
docker run -d --name trunifact-drill -v trunifact-drill:/data trunifact-server:latest --mode fake
docker exec trunifact-drill curl -s http://127.0.0.1:18082/admin/state | head -c 300
# （假付款模式不對帳、不寄信；只確認狀態和金鑰讀得到。用第 5 步的 /api/key 檢查一個安裝識別碼 → 200）
# 4. 收拾
docker rm -f trunifact-drill && docker volume rm trunifact-drill && shred -u key-out/trunifact-key-<日期>.enc
```

上線時驗證（PL8）。PL8 的完整演練要在正式的 volume 上照「還原」走一次（開賣前，還沒有買家時）。

2026-12-09 本機實測（Docker、假付款模式、假的 S3 端點）：一個啟用的安裝 `/api/key` 200 → 刪掉 `subscriptions.tsv` 後 403 `not-activated` →
`restore.sh latest` 1.0 秒 → 重啟後 `LOAD subscriptions=1`，同一個安裝 `/api/key` 200。
密語錯：回 1，`/data` 沒變，暫存資料夾是空的。volume 沒有私鑰：回 1，說明先放回私鑰。

2026-12-18 本機實測（L6 的清單和確認；Git Bash 和 Docker，假的貯體）：備份後 `restore latest` 輸入 `yes`：還原成功，`/data` 裡沒有 `MANIFEST`。
輸入 `no`、沒有標準輸入、改了名字的舊備份、沒有 `MANIFEST` 的備份（這一版之前的 `backup.sh` 做的）、`MANIFEST` 時間格式不對：
都停止，`/data` 沒有改，回 1。放進備份時複製失敗：搬回原本的狀態，回 1。
`docker compose --profile tools run --rm -T restore latest` 和演練的 `docker run --rm -i …` 都讀得到輸入的 `yes`；
演練指令沒有 `-i` 時讀不到，停止。演練的四步照上面的指令跑完（私鑰用 `KEY_COPY_PASSPHRASE` 代替 `-it` 輸入），`LOAD subscriptions=2`。

---

## 9. 退款

這一節是買家申請的全額退款。停止服務或終止訂閱時的部分退款，照第 13 節。

規則（D10、退款政策）：每次扣款後 14 天內申請，全額退；退款時**同時立刻取消**那份訂閱。Paddle 退款後不會自動取消訂閱（`docs/tracking.md` TR159 (4)）。

1. 確認申請人：信要從訂閱的 email 寄來，或在 Paddle 能對到交易。
2. 在 Paddle 的儀表板退全額：Transactions → 找到那一筆 → Refund → 選原因 → 在 Refund amount 填全額 → Continue → 核對 → Request refund。
   - 狀態先是 `pending_approval`，再變成 `approved` 或 `rejected`。被拒絕時，連絡 Paddle 的賣家支援。
   - 正式環境在這些條件都成立時自動核准：帳號已驗證而且啟用、金額不超過 US$400、金額小於帳戶餘額、買家不是用銀行轉帳付款。
     其他情況由 Paddle 審核（2026-12-17 讀 Paddle 官方文件）。剛開賣、餘額不夠時，要等審核。
   - 上線時驗證（PL8）。
3. **同時**立刻取消那份訂閱（不是期末取消）。兩種做法擇一：
   - Paddle 儀表板：Customers → 那位買家 → Subscriptions 裡的那份訂閱 → Cancel subscription → 選立刻（immediately）。
     Paddle 文件沒有寫這裡能不能選立刻；沒有這個選項時，用下面的指令。上線時驗證（PL8）。
   - VPS：`docker exec trunifact curl -s -X POST 'http://127.0.0.1:18082/admin/paddle/cancel?sub=<訂閱編號>&when=immediately'`
4. 確認伺服器收到取消：`/admin/state` 裡那份訂閱的 `status` 是 `canceled`。
   買家的 Trunifact 在本機的使用憑證到期後（最多 1 天）顯示「這份訂閱已經取消」（英文介面：This subscription is canceled）。
5. 回信給買家：已經退款、訂閱已經取消、退款由 Paddle 退回原來的付款方式。

---

## 10. 兩個分頁產生兩份訂閱

同一個 email 在兩個分頁同時結帳，會產生兩份有效訂閱（D19，TR159 (1)）。處理：**取消沒有用來啟用的那一份，全額退款。**

1. 找出來：伺服器紀錄有 `WARNING second-valid-subscription email=<email>`。容器的紀錄只留最近 30 MB，所以查 `server.log` 和它的全部編號檔：
   ```bash
   docker exec trunifact sh -c 'grep -h second-valid-subscription /data/server.log*'
   ```
   或買家來信說被扣了兩次。
2. 在 `/admin/state` 找這個 email 的兩份訂閱。`install` 有值的是用來啟用的那一份，**留著**。
   兩份都沒有啟用時，留比較早建立的那一份（`created`）。
3. 另一份：照第 9 節第 2、3 步，全額退款並立刻取消。
4. 確認留下的那一份 `status` 是 `active`，取消的那一份是 `canceled`。
5. 寫信給買家：重複的那一份已經取消並退款；用哪一個授權碼都可以啟用，但只有留下的那一份會繼續扣款（取消的那份的授權碼之後會得到「訂閱已經取消」）。

---

## 11. 手動刪除一位買家的資料

買家來信要求刪除時，30 天內處理（隱私權政策；D23）。程式沒有刪除功能（TR164），照下面手動做。

### 要先知道的事（2026-12-09 本機實測，Docker、假的 Paddle API）

- 伺服器每次啟動都向 Paddle 對帳。
- **已取消**的訂閱，從 `subscriptions.tsv` 刪掉後重啟：**不會**被補回（`skipped-canceled=1`）。
- **還有效**（active）的訂閱，刪掉後重啟：**會**被補回，給新的授權碼，**還寄一封授權碼信**。
- 所以：先在 Paddle 立刻取消那份訂閱（第 9 節第 3 步），等 `status` 變成 `canceled`，再刪。
- 讀程式（沒有實測）：刪掉之後，Paddle 如果再送那份訂閱的 `subscription.*` 通知，伺服器會把它補回成一份 canceled 的訂閱（不寄信）。刪完後 30 天內看一次紀錄。

### 哪些地方有這位買家的資料

依 2026-12-09 的資料盤點（`research-terms/2-data-inventory.md`，CompanyofOne paddle-live PL6 拿它對照隱私權政策）。那個檔不在兩個 repo 裡，這張表就是現在的紀錄：

| 地方 | 內容 | 怎麼找 |
|---|---|---|
| `/data/subscriptions.tsv` | 訂閱編號、email、授權碼、完成頁 token、安裝識別碼、被取代的安裝識別碼、Paddle 訂閱編號 | email |
| `/data/orders.tsv` | 結帳編號、email、連到的訂閱。只有付款通知到了的結帳；沒付款的結帳不存 | email |
| `/data/outbox/*-code.txt`、`*-otp.txt`、`*-already.txt` | 授權碼信、驗證碼信、「已經有訂閱」信的全文（含 email） | `grep -l <email>` |
| `/data/server.log`、`server.log.1` 到 `.19` | 重要的事。客戶的 email（MAIL、MAIL-ERR、PAY、PADDLE-SUB、WARNING）；訂閱編號和安裝識別碼（ACTIVATE、REPLACED、UNBIND）。來源 IP 不寫 | email、我方訂閱編號、安裝識別碼、Paddle 訂閱編號 |
| `/data/requests.log`、`requests.log.1` 到 `.39` | 一般請求的紀錄，不在每日備份裡。安裝識別碼和我方訂閱編號（KEY）；Paddle 的客戶編號和訂閱編號（PRECHECK、PADDLE-API）；結帳編號（CHECKOUT）。網址上的 `email=` 寫成 `email=…`。有人把 email 放在網址的其他位置時，仍會照樣寫進 REQ 行。來源 IP 不寫 | 同上 |
| `/data/events/<event_id>.json` | Paddle 通知原文（含 `customer_id`，其他欄位沒有盤點） | Paddle 訂閱編號、`ctm_` 客戶編號 |
| `/data/events.log` | 通知的時間、event_id、Paddle 訂閱編號 | Paddle 訂閱編號 |
| `/data/pre-restore-*/` | 還原時搬開的舊狀態（上面全部的檔案） | 同上 |
| 容器的紀錄（`docker compose logs`） | 和 `server.log*`、`requests.log*` 相同的行（json-file，最多 3 × 10 MB） | 重建容器時清掉 |
| R2 備份貯體 | 每日備份（加密）裡有上面的檔案 | 生命週期規則 14 天後刪除（第 7 節） |
| `qilinfish@qilinfish.com` 轉到的 Gmail 信箱 | 買家的來信 | 手動 |
| Cloudflare Email Sending | 寄出的信的紀錄：保留什麼未確認 | 上線時驗證（PL8） |
| Paddle | 付款和客戶資料。Paddle 是獨立的資料管理者 | 告訴買家向 Paddle 要求 |

`seen-events.txt` 只有 event_id，不刪（刪了會重複處理舊通知）。

### 步驟

1. 確認申請人：信要從那個 email 寄來。
2. 查出這位買家的識別碼：
   ```bash
   docker exec trunifact grep -iF '<email>' /data/subscriptions.tsv | cut -f1,2,5,7  # 我方訂閱編號、email、狀態、安裝識別碼
   docker exec trunifact curl -s http://127.0.0.1:18082/admin/state                  # 對應的 paddle_subscription、replaced_installs
   ```
   只用第 2 欄的 email 和申請人**一字不差**的那幾行（`grep -iF` 也會列出別人的 email，例如 `xalice@…`，那些不要）。
   記下：email（照第 2 欄的寫法）、我方訂閱編號（`sub_…`）、Paddle 訂閱編號（`sub_01…`）、安裝識別碼（含被取代的）。
   `events/` 裡找 `ctm_` 客戶編號：
   ```bash
   docker exec trunifact sh -c 'grep -rl "<Paddle 訂閱編號>" /data/events | xargs -r grep -ho "\"customer_id\":\"[^\"]*\"" | sort -u'
   ```
3. 訂閱還有效時，先在 Paddle 立刻取消（第 9 節第 3 步），確認 `status` 是 `canceled`。
4. 停伺服器：`docker compose stop trunifact`。
5. 進到 volume：
   ```bash
   docker run --rm -it -v trunifact-data:/data --entrypoint bash trunifact-server:latest
   ```
   在裡面（把 `<…>` 換成第 2 步查到的值，一行一個；`E` 是 email，`I` 是其他識別碼）。
   `E` 照紀錄檔裡的寫法填（伺服器存的是小寫）：來信寫 `Alice@Gmail.com`、`subscriptions.tsv` 第 2 欄是 `alice@gmail.com`，就填 `alice@gmail.com`。
   ```bash
   cd /data
   E='<email>'
   I='<我方訂閱編號>
   <Paddle 訂閱編號>
   <客戶編號>
   <安裝識別碼1>
   <安裝識別碼2>'
   export E I
   # m <檔案>：印出申請人的行；m -v <檔案>：印出其他行。比對固定文字（不是規則式），整個值要一字不差：
   #   email：tab 分開的一欄，或空白分開的一個字（「名稱=值」只比 = 後面），要和 E 的一行完全相同
   #   識別碼：一行切成英數字和底線的字，要和 I 的一行完全相同
   # 安全檢查：E 的值沒有 @、I 的值不是 10 個以上的英數字和底線（含還沒換掉的 <…>），就停止
   m() { v=0; [ "$1" = -v ] && { v=1; shift; }
     awk -v v="$v" 'BEGIN { ne = split(ENVIRON["E"], e, "\n"); ni = split(ENVIRON["I"], x, "\n")
         for (i = 1; i <= ne; i++) { s = e[i]; sub(/^[ \t]+/, "", s); sub(/[ \t]+$/, "", s); if (s == "") continue
           if (s !~ /@/ || s ~ /[ \t<>]/) { print "E 的值不對：" s > "/dev/stderr"; exit 2 }; em[s] = 1; c++ }
         for (i = 1; i <= ni; i++) { s = x[i]; sub(/^[ \t]+/, "", s); sub(/[ \t]+$/, "", s); if (s == "") continue
           if (s !~ /^[A-Za-z0-9_]+$/ || length(s) < 10) { print "I 的值不對：" s > "/dev/stderr"; exit 2 }; id[s] = 1; c++ }
         if (!c) { print "E 和 I 都是空的" > "/dev/stderr"; exit 2 } }
       { h = 0; n = split($0, t, "\t"); for (i = 1; i <= n && !h; i++) if (t[i] in em) h = 1
         n = split($0, t, /[ \t]+/); for (i = 1; i <= n && !h; i++) { w = t[i]; p = index(w, "="); if (p) w = substr(w, p + 1); if (w in em) h = 1 }
         n = split($0, t, /[^A-Za-z0-9_]+/); for (i = 1; i <= n && !h; i++) if (t[i] in id) h = 1
         if (h != v) print }' "$@"; }
   m /dev/null || exit 1
   # 要處理的檔案：兩種紀錄都含全部編號檔（server.log.1 到 .19、requests.log.1 到 .39）
   F="subscriptions.tsv orders.tsv events.log $(ls server.log server.log.[0-9]* requests.log requests.log.[0-9]* 2>/dev/null)"
   # 先看會刪什麼：每一行整行印出來，前面是檔名；outbox 和 events 印出要刪的檔名
   for f in $F; do [ -f "$f" ] && m "$f" | sed "s|^|$f：|"; done
   for f in outbox/* events/*; do [ -f "$f" ] && m "$f" | grep -q . && echo "要刪的檔：$f" && m "$f" | cut -c1-300; done
   ```
   **逐行看**：每一行都要是申請人的（email 一字不差，或含第 2 步查到的識別碼）。有一行不是，就 `exit`，不要往下做：
   多半是 `I` 填錯了一個識別碼，回到第 2 步查清楚再從第 5 步重來。
   紀錄最多 3 GB，指令一行一行讀，不把檔案整個讀進記憶體。
   暫存檔放在同一個檔案旁邊（`.deleting-<檔名>`，在 volume 裡），不放 `/tmp`：每次只有一個，最大是一個紀錄檔（50 MB）。
   改完用 `cat` 寫回原來的檔案，擁有者和權限不變：
   ```bash
   for f in $F; do
     [ -f "$f" ] || continue
     m "$f" | grep -q . || continue                        # 沒有要刪的行：不動這個檔
     m -v "$f" > ".deleting-$f"; [ $? -eq 0 ] || { echo "$f：讀取失敗，停止"; rm -f ".deleting-$f"; exit 1; }
     cat ".deleting-$f" > "$f" && rm -f ".deleting-$f"
   done
   for f in outbox/* events/*; do [ -f "$f" ] && m "$f" | grep -q . && rm -f "$f"; done
   for d in pre-restore-*/; do [ -d "$d" ] && echo "還有 $d：確認不再需要就 rm -rf $d"; done
   ls -a | grep '^\.deleting-' && echo "上面的暫存檔還在：照著刪除前的步驟檢查那個檔案"
   # 最後檢查：用比較寬的固定文字（含在一行的任何位置）找剩下的，印成「/data/<檔名>:<行號>:<整行>」。只列出，不刪
   #   email 不分大小寫（Alice@Gmail.com 也列出）；識別碼分大小寫。上面刪除用的比對都分大小寫
   left() { r=$( { printf '%s\n' "$E" | sed 's/^[ \t]*//; s/[ \t]*$//; /^$/d' > /tmp/ids-e && grep -rniF -f /tmp/ids-e /data --exclude-dir=keys
       printf '%s\n' "$I" | sed 's/^[ \t]*//; s/[ \t]*$//; /^$/d' > /tmp/ids-i && grep -rnF -f /tmp/ids-i /data --exclude-dir=keys; } | sort -u )
     rm -f /tmp/ids-e /tmp/ids-i; if [ -n "$r" ]; then printf '%s\n' "$r"; else echo "沒有剩下"; fi; }
   left
   ```
   印出「沒有剩下」就 `exit`。印出行的話，還不要 `exit`，逐行看：
   - 不是申請人的（例如別人的 email 含申請人的 email，像 `xali+ce@…` 含 `ali+ce@…`）：不用管。
   - 是申請人的：上面的指令漏掉了。email 不在固定的位置（例如寫在網址中間）時會這樣。照下面處理：
     - 在 `outbox/` 或 `events/` 裡：`rm -f <檔名>`。
     - 在 `pre-restore-*/` 裡：照上面「還有 …」的提示，確認不再需要就整個刪掉。
     - 在其他檔：用下面的指令一次刪一行。`<檔名>` 不含 `/data/`，`<行號>` 是冒號中間的數字。
   ```bash
   f='<檔名>'; n='<行號>'
   if [ ! -f "$f" ]; then echo "沒有這個檔：$f"; else case "$n" in ''|*[!0-9]*) echo "行號不對：$n";;
     *) sed "${n}d" "$f" > ".deleting-$f" && cat ".deleting-$f" > "$f" && rm -f ".deleting-$f";; esac; fi
   left
   ```
   刪一行，行號就會變，所以每次都用 `left` 重新印出來的行號。直到剩下的行都不是申請人的、或印出「沒有剩下」，才 `exit`。
   2026-12-18 本機實測（Git Bash 和 `eclipse-temurin:21-jre` 容器，假資料：申請人 `ali+ce@gmail.com` 和另一位買家 `alice@gmail.com`，
   有 `server.log`、`.1`、`requests.log`、`.1`、outbox、events）：照這兩段指令做，申請人的行和檔全部不見，另一位買家的行和檔全部還在；
   申請人換成另一位，結果相反；兩個環境的結果逐檔相同。`requests.log` 多放一行申請人的（email 寫在網址中間）和一行別人的
   （`xali+ce@…`）時，最後檢查印出這兩行，用上面一次刪一行的指令刪掉申請人那一行，別人那一行還在。
6. 重建容器（清掉容器紀錄裡的同樣幾行），看對帳：
   ```bash
   docker compose up -d --force-recreate
   docker compose logs --tail=40 trunifact | grep -E 'SYNC|PADDLE-SUB'
   ```
   預期 `skipped-canceled` 至少 1，而且沒有這個 email 的 `PADDLE-SUB created`。有的話代表訂閱還沒取消：回到第 3 步。
7. R2 的備份：生命週期規則會在 14 天內刪掉含有這位買家資料的舊備份。不用手動刪。
8. Gmail 裡買家的來信：回信後依自己的保存標準處理。
9. 回信給買家：已經刪除；舊備份會在 14 天內自動刪除；Paddle 保存的付款資料要向 Paddle 要求（附 Paddle 的連絡方式）。

---

## 12. 上線時驗證（PL8）的清單

開賣前本機做不到、要在 VPS 或真的帳號上確認的事：

1. 官網的 Docker 網路名稱；`cloudflared` 用 `trunifact:8080`、`trunifact:8081` 連得到（第 2 節第 1、9 步）。
   2026-12-20 已做：經 tunnel 的網址都量到預期的狀態碼（第 2 節第 9、10 步的紀錄）。
2. 儀表板 tunnel 路由：有 Path 的規則排在前面；`/webhooks/paddle` 到 8081、其他到 8080、`/admin/state` 404（第 2 節第 9、10 步）。
   2026-12-20 已做：兩筆路由加好，第 10 步的七個網址全部符合（第 2 節第 9 步的紀錄）。
3. Paddle 正式環境的通知送得到（第 2 節第 11 步）。
4. default payment link 設成 `https://trunifact.qilinfish.com/pay` 後，Paddle 接受；帶 `_ptxn` 打開這一頁會開結帳（第 3 節第 8 項）。
5. 從 VPS 拿回的公鑰檔是一行 ASCII，`build.ps1` 讀得到、jar 裡的公鑰和 VPS 的相同（第 2 節第 8 步）。
6. 真的寄信：授權碼信、驗證碼信有沒有進垃圾信匣；發版通知和還原說明的寄法（第 6、8 節）。
7. R2 自訂網域 `download.qilinfish.com` 下載、SHA-256 相同（第 6 節第 4 步）。真的 R2 的 SigV4（本機只對假的端點驗過）。
8. VPS 上的 cron 備份、R2 生命週期規則、在 VPS 上還原一次（第 7、8 節）。
9. 正式環境的退款核准、立刻取消（第 9 節）；封存價格的效果、部分退款的金額含不含稅（第 13 節）。
10. 真卡訂閱、取消、退款（第 2 節第 13 步）。
11. 在沒有裝過 Trunifact 的電腦執行未簽章安裝檔；Trunifact 開著的時候安裝新版（第 6 節）。
12. 手動刪除一位買家的資料，在正式環境走一次（第 11 節）。
13. 容器帶新的伺服器參數（`--admin-port`、`--site-url`、`--public-url`、`--release-url`、`--mail-from`、`--otp-*`、`--start-*`、`--log-max-bytes`）啟動。
    2026-12-20 已做：容器在 VPS 由 `deploy/compose.yml` 啟動，`ls-status`（`docker compose ps`）正常，`ls-logs` 印出 `START` 行（`DEPLOY.md`「部署動作」的紀錄）。
    compose 傳 `--admin-port`、`--site-url`、`--public-url`、`--release-url`、`--mail-from`、`--otp-min-gap-seconds`、`--otp-max-per-hour`；`--start-*`、`--log-max-bytes` 沒有傳，用伺服器的預設值。

---

## 13. 停止服務或終止訂閱：通知和退款

規則（服務條款第 8 段、退款政策第 2 段）：

| 情況 | 通知 | 退款 |
|---|---|---|
| A. 停止提供 Trunifact，或不是因為買家違反條款而終止訂閱 | **事先**寄 email | 退還這一期還沒使用的部分 |
| B. 買家嚴重違反服務條款第 8 段 | 寄 email 告訴買家原因 | 不退未使用的部分。買家在扣款後 14 天內申請退款時，照第 9 節 |

條款沒有寫「事先」是幾天，這裡也不定最少天數。信裡一定要寫訂閱什麼時候結束（使用者 2026-12-17 決定）。

情況 A 有兩種做法，**優先用 A1**：

- **A1 用到期末**：排定在這一期結束時取消。買家用完已經付款的時間，沒有未使用的部分，不用退款。
- **A2 期中結束**：只有不能等到期末時才用。要立刻取消，並退部分款項。

### A1. 用到期末

1. 停止整個服務時，先停止新的訂閱：在 Paddle 封存 Trunifact 的價格。伺服器沒有停止新訂閱的開關。
   Paddle 文件寫封存的項目不能再使用，但沒有寫明現有的訂閱會怎樣，所以第 2、3 步要在同一天做完。上線時驗證（PL8）。
2. 列出還沒取消的訂閱（我方訂閱編號、Paddle 訂閱編號、狀態、排定的變更、email）：
   ```bash
   docker exec trunifact awk -F'\t' '$5!="canceled"{print $1, $13, $5, $15, $2}' /data/subscriptions.tsv
   ```
   只終止一位買家時，只處理那位買家的那一行。
3. 先寄信（下面的範本 A1），再排定取消。每一份訂閱做一次：
   ```bash
   docker exec trunifact curl -s -X POST 'http://127.0.0.1:18082/admin/paddle/cancel?sub=<訂閱編號>&when=next_billing_period'
   ```
   - 回應的 `scheduled_change` 是 `cancel@<這一期結束的時間>`。
   - 狀態是 `past_due` 的訂閱沒有付這一期的錢：改用 `when=immediately`，不用退款。
   - Paddle 在下次扣款前 30 分鐘內不接受取消。這時等扣款完成，再排定取消。
4. 再跑一次第 2 步的指令。每一行的排定變更都要有 `cancel@…`；出現新的訂閱時，對它做第 3 步。
5. 每週再跑一次，直到全部取消。買家可以在 Paddle 的客戶頁面按「Don't cancel」撤回取消；撤回時 `cancel@…` 會變成 `-`，要重新排定。
6. 停止整個服務時，訂閱伺服器要開到最後一份訂閱變成 `canceled`。提早關掉，買家的 Trunifact 最晚一天後就不能用。

### A2. 期中結束，退部分款項

1. 決定結束的時間（UTC），寄信（範本 A2）。**結束之前**就要寄。
2. 到了結束的時間，立刻取消：
   ```bash
   docker exec trunifact curl -s -X POST 'http://127.0.0.1:18082/admin/paddle/cancel?sub=<訂閱編號>&when=immediately'
   ```
   確認 `/admin/state` 裡那份訂閱的 `status` 是 `canceled`。
3. 查這份訂閱每一次扣款的交易編號、計費期間、含稅總額：
   ```bash
   docker exec -e P='<Paddle 訂閱編號>' trunifact sh -c '
   grep -l "\"event_type\":\"transaction.completed\"" /data/events/*.json | xargs -r grep -l "$P" | while read f; do
     echo "$(grep -o "\"id\":\"txn_[^\"]*\"" $f | head -1) $(grep -o "\"billing_period\":{[^}]*}" $f | head -1) $(grep -o "\"grand_total\":\"[0-9]*\"" $f | head -1) $(grep -o "\"currency_code\":\"[A-Z]*\"" $f | head -1)"
   done | sort -u'
   ```
   用結束時間落在 `starts_at` 和 `ends_at` 之間的那一筆。`grand_total` 是那個幣別的最小單位（`500` USD ＝ US$5.00）。
   沒有結果時，在 Paddle 的儀表板查那一筆交易。
4. 算退款金額。用含稅總額按時間比例計算，不足一分的算一分（使用者 2026-12-17 決定）：
   ```bash
   calc(){ total=$1; s=$(date -ud "$2" +%s); e=$(date -ud "$3" +%s); t=$(date -ud "$4" +%s); [ $t -ge $s ] && [ $t -le $e ] && echo "退 $(( (total*(e-t) + (e-s) - 1) / (e-s) ))" || echo "結束時間不在這一期裡"; }
   calc <grand_total> <starts_at> <ends_at> <結束時間>
   ```
   例：`calc 500 2027-01-03T00:00:00Z 2027-02-03T00:00:00Z 2027-01-13T00:00:00Z` 得到 `退 339`，也就是 US$3.39（31 天還剩 21 天）。
5. 在 Paddle 的儀表板退部分款項：
   1. Transactions → 找到那一筆（`txn_…`）→ Refund。
   2. 從選單選原因。
   3. 在 **Refund amount** 填第 4 步的金額，按 Continue。
   4. 核對含稅的退款總額等於第 4 步的金額，再按 Request refund。Paddle 文件沒有寫這一格含不含稅；總額不同時，回上一步改。上線時驗證（PL8）。
6. 核准的條件和狀態同第 9 節第 2 步。同一筆交易有退款在等核准時，不能再送另一筆。
7. 買家之後在扣款後 14 天內申請全額退款時，照第 9 節退剩下的金額。

### B. 買家嚴重違反條款

1. 記下違反了服務條款第 8 段的哪一項，和你看到的事實。
2. 立刻取消（A2 第 2 步的指令），確認 `status` 是 `canceled`。
3. 寄信說明原因（範本 B）。

### 信的範本

信一律用英文（subscription-english D6），用 `qilinfish@qilinfish.com` 寄。寄給多位買家時，收件人全部放**密件副本**。寄信的工具同第 6 節第 7 步。

範本 A1（用到期末）：
```
Subject: Your Trunifact subscription will end

<We will stop providing Trunifact. / We will end your Trunifact subscription.> Reason: <one or two lines>.
Your subscription ends at the end of your current billing period. You can use Trunifact until then, and you will not be charged again.
Export the compiled information you need before that date. Trunifact stops working within one day after the subscription ends, and then you cannot view or export compiled information in it. Your compiled information and files stay on your computer. We do not delete them.
To see the end date, open Paddle's customer page: https://trunifact.qilinfish.com/en/billing
If you have questions, reply to this email.
```

範本 A2（期中結束）：
```
Subject: Your Trunifact subscription will end on <date>

<We will stop providing Trunifact. / We will end your Trunifact subscription.> Reason: <one or two lines>.
Your subscription ends on <date> (UTC), and you will not be charged again. We will refund the unused part of your current billing period. Paddle sends the refund to your original payment method.
Export the compiled information you need before that date. Trunifact stops working within one day after the subscription ends, and then you cannot view or export compiled information in it. Your compiled information and files stay on your computer. We do not delete them.
If you have questions, reply to this email.
```

範本 B（違反條款）：
```
Subject: We have ended your Trunifact subscription

We ended your Trunifact subscription on <date> because of a serious breach of section 8 of our Terms of Service: <which rule, and what happened>.
Trunifact stops working within one day. You will not be charged again. Your compiled information and files stay on your computer. We do not delete them.
Terms of Service: https://qilinfish.com/en/terms
If you think this is a mistake, reply to this email.
```
