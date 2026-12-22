# 部署指南 — Cloudflare Tunnel + Email Routing

把 `qilinfish.com` 接到你自己機器（或 VPS）上跑的 Spring Boot，全程不用開公網埠。

---

## 架構

```
            ┌─────────────────────────┐
 訪客 ─────►│ Cloudflare Edge          │
            │  · CDN / WAF / TLS       │
            │  · DNS qilinfish.com     │
            │  · Email Routing (MX)    │
            └────────┬────────────────┘
                     │ Tunnel (outbound only)
                     ▼
            ┌─────────────────────────┐
            │ 你的伺服器               │
            │  ├─ qilinfish-web :8080  │  Spring Boot
            │  └─ cloudflared          │  Tunnel client
            └─────────────────────────┘

寄信流程:
  使用者填表單 → Spring Boot → Gmail SMTP
                              → 寄到 qilinfish@qilinfish.com
                              → Cloudflare Email Routing 轉發
                              → 你的 qilinfish@gmail.com 收到
```

---

## Step 1 — 在 Cloudflare 加入網域

1. Cloudflare Dashboard → **Add a site** → 輸入 `qilinfish.com`
2. 依指示把 Name Servers 切到 Cloudflare 提供的兩個 NS

---

## Step 2 — 設定 Cloudflare Email Routing（收信）

1. Dashboard → 選擇 `qilinfish.com` → **Email** → **Email Routing**
2. **Enable Email Routing**（系統會自動幫你加 MX / SPF / DKIM）
3. **Destination addresses** → 加入 `qilinfish@gmail.com` → 認證
4. **Routing rules** → Custom address：
   - `qilinfish@qilinfish.com` → `qilinfish@gmail.com`
   - 也可以加 catch-all：`*@qilinfish.com` → `qilinfish@gmail.com`

> 重要：Email Routing 只負責**接信轉發**。寄信走 Gmail SMTP（下一步）。

---

## Step 3 — 開 Gmail App Password（寄信）

1. 必須先開啟 Google 帳號的 **2-Step Verification**
2. 前往 https://myaccount.google.com/apppasswords
3. 產生一組 16 字元應用程式密碼，記下來

---

## Step 4 — 建立 Cloudflare Tunnel

1. Dashboard → **Zero Trust** → **Networks** → **Tunnels** → **Create a tunnel**
2. 選 **Cloudflared**，命名為 `qilinfish-web`
3. 複製出現的 **Tunnel Token**（很長一串）
4. 進入 Tunnel 的 **Public Hostname** 頁籤，新增：
   - Subdomain: 留空（或 `www`）
   - Domain: `qilinfish.com`
   - Service: `HTTP` → `qilinfish-web:8080`
   - 同樣再加一筆 `www.qilinfish.com` → `qilinfish-web:8080`

---

## Step 5 — 部署到伺服器

```bash
# 1. 把整個 repo clone 到伺服器
git clone <repo-url> qilinfish_web
cd qilinfish_web

# 2. 建立 .env
cp .env.example .env
vi .env
# 填入：
#   MAIL_USERNAME = qilinfish@gmail.com
#   MAIL_PASSWORD = (Step 3 拿到的 App Password)
#   MAIL_TO       = qilinfish@qilinfish.com
#   CLOUDFLARE_TUNNEL_TOKEN = (Step 4 拿到的 Token)
#   LEGAL_NAME    = 服務提供者的法定名稱（空白時 /terms、/privacy、/refund 都是 404）
#   SUBSCRIPTION_SERVER_URL = 訂閱伺服器的網址，產品頁方案表的按鈕連到這裡加 /（不填時是 https://trunifact.qilinfish.com）

# 3. 啟動
docker compose up -d --build

# 4. 查看狀態
docker compose ps
docker compose logs -f qilinfish-web
docker compose logs -f cloudflared
```

幾分鐘後，`https://qilinfish.com` 就會指向你的 Spring Boot 服務。

訂閱伺服器（`license-server/`）是同一個 repo 裡的另一個 compose project，部署步驟在 `license-server/OPERATIONS.md`。上面和下面官網的部署動作不會動到它。

---

## 連進伺服器

伺服器是 Contabo 的 VPS，帳號 `sihaogu`，repo 在 `~/qilinfish_web`。IP 只寫在本機的 `~/.ssh/config`，不進這份文件。
（設定完成並驗證：2026-12-07。）

### 兩把金鑰，兩個別名

| 別名 | 金鑰 | 誰用 | 能做什麼 |
|------|------|------|----------|
| `CONTABO` | `~/.ssh/id_ed25519_contabo` | 人 | 完整的 shell |
| `CONTABO-DEPLOY` | `~/.ssh/id_ed25519_contabo_deploy` | Claude Code | 只有下面八個部署動作 |

- **人用的金鑰**有 passphrase，**不放進 ssh-agent**。這是刻意的：放進去的話，任何以這個 Windows 帳號執行的程式（包括 Claude Code）都能拿它登入。
- **部署金鑰**有 passphrase，由 Windows 的 `ssh-agent` 服務保管，所以可以無人值守使用。它在伺服器的 `~/.ssh/authorized_keys` 裡帶著 `restrict,command="…/qilinfish-dispatch"`：
  不管用戶端送什麼指令，伺服器都只執行那支腳本，也不給 shell、不給連接埠轉送。

### 自己登入（人）

```powershell
ssh -i $env:USERPROFILE\.ssh\id_ed25519_contabo CONTABO
```

1. 出現 `Enter passphrase for key '…id_ed25519_contabo':` 時，輸入這把金鑰的 passphrase（畫面不會顯示字元）。
   passphrase 只在本機解開私鑰，不會送到網路上。
2. 登入後就是一般的 shell。改 `.env`、匯出 `survey.db`、排查問題都在這裡做。
3. 如果它改問 `sihaogu@…'s password:`，代表金鑰沒被接受（passphrase 打錯三次，或公鑰不在伺服器上）；
   按 Ctrl+C 重來，不要輸入伺服器密碼。

### 部署動作（Claude Code，人也可以用）

本機入口是 `C:\Users\<你>\.local\bin\qilinfish-vps.ps1`。它是這台電腦的配置，不進版控；
內容只有一件事：用 Windows 內建的 `C:\Windows\System32\OpenSSH\ssh.exe` 連 `CONTABO-DEPLOY` 並送出動作名稱。

| 動作 | 伺服器上執行的內容 |
|------|--------------------|
| `deploy` | `git pull --ff-only`，重啟 `qilinfish-web` 和 `cloudflared` |
| `deploy-build` | `git pull --ff-only`，`docker compose up -d --build`，再重啟 `cloudflared` |
| `status` | `docker compose ps` |
| `logs -Lines N` | `docker compose logs --tail=N qilinfish-web`（N 最多 500） |
| `ls-status` | 訂閱伺服器：在 `license-server/deploy` 跑 `docker compose ps` |
| `ls-deploy` | 訂閱伺服器：`git pull --ff-only`，在 `license-server/deploy` 跑 `docker compose build`、`docker compose up -d` |
| `ls-logs -Lines N` | 訂閱伺服器：`docker compose logs --tail=N trunifact`（N 最多 500），只印白名單裡的行 |
| `ls-check` | 訂閱伺服器：在容器裡量 `/admin/state`（管理埠）和 `/subscribe`（主埠），只印狀態碼 |

訂閱伺服器的四個動作（`ls-` 開頭，使用者 2026-12-20 決定加）：

- `ls-logs` 只印確定沒有客戶資料的行：啟動、金鑰產生、載入的筆數、Paddle 設定、對帳總結、通知被拒、結帳限速、容器結束、Java 例外的堆疊。
  Paddle 設定那一行在 `paddle-live.conf` 的 `PORTAL_URL` 是空的時候不印（白名單要 `portal=` 後面有字）。
  處理完的 Paddle 通知（`EVENT` 行，含 Paddle 訂閱編號）不印：要確認通知處理成功，用人的金鑰照 `license-server/OPERATIONS.md` 第 2 節第 11 步看 `EVENT` 行。
  有 email、授權碼、訂閱編號、安裝識別碼的行都不印，最後印出藏了幾行。錯誤和例外只印類別名稱，不印訊息；
  要看訊息（例如「設定檔缺 PRICE_ID」）得用人的金鑰登入。先取最後 N 行再篩選，所以印出的行數會少於 N。
- `ls-check` 每次會讓伺服器在 `server.log` 多寫一行 `ADMIN-REQ`（管理請求算重要的事，`LicenseServer.java` 的 `important()`；`server.log` 會進每日備份）。
- `ls-deploy` 會重建容器：停機幾秒，記憶體裡的驗證碼不見。它的 `git pull` 也會更新官網的檔案，但不重啟官網。
- 部署金鑰做不到的事：讀寫 `server.env`、`backup.env`、`.env`、`paddle-live.conf`，備份、還原、私鑰副本、管理請求。這些用人的金鑰登入做（`license-server/OPERATIONS.md`）。
- 2026-12-20 只在本機用假的 `docker` 和 `git` 測過（24 個惡意或錯誤的輸入都回 2、不執行任何指令）。同一天訂閱伺服器在 VPS 第一次啟動後實測：`ls-status`、`ls-check`（`admin-state 200`、`subscribe 200`）、`ls-logs`（顯示 `KEYPAIR`、`KEYFILE`、`LOAD`、`SYNC`、`START` 五行，另外 4 行沒有顯示）都正常。`ls-deploy` 還沒有在 VPS 上跑過。

一定要用 Windows 內建的 `ssh.exe`：這台電腦的 `PATH` 上排第一的 `ssh` 是隨 Git 來的另一套，它讀不到 Windows ssh-agent 裡的金鑰，會直接驗證失敗。

### 伺服器端的腳本

裝在 `~/.local/bin/qilinfish-dispatch`（權限 755），**在 repo 外面**——放在 repo 裡的話，改 repo 就能改它。
下面是參考副本；改了這裡不會影響伺服器，要改得登入伺服器手動換檔。

```sh
#!/bin/sh
# Claude Code 的部署金鑰只能執行這支腳本（authorized_keys 的 command=）。
# 允許的動作：
#   官網：        deploy | deploy-build | status | logs [N]
#   訂閱伺服器：  ls-status | ls-deploy | ls-logs [N] | ls-check
# 不允許：讀寫 server.env / backup.env / .env / paddle-live.conf、備份、還原、keycopy、
#         自由參數的 docker exec、down、刪 volume。除了數字 N 以外沒有任何自由參數。
set -euf
cd "$HOME/qilinfish_web"
set -- ${SSH_ORIGINAL_COMMAND:-}

# 訂閱伺服器的紀錄只印「確定不含客戶資料」的行（白名單）。其他行一律不印，只在最後印出藏了幾行。
# 例外和錯誤只印類別名稱，不印訊息（訊息可能含 email、授權碼、Paddle 編號）。
# 不用 {n} 次數寫法和 [[:digit:]]：舊版 mawk 不支援。
ls_filter() {
  awk '
  BEGIN {
    D = "[0-9]"
    TS = "^" D D D D "-" D D "-" D D "T" D D ":" D D ":" D D "(\\.[0-9]+)?Z "
    CLS = "[A-Za-z_$][A-Za-z0-9_.$]*"
    hidden = 0
    # START 行（LicenseServer.java 149–151 行）逐欄比對；值全部來自啟動參數和設定，不是客戶資料
    U = "https?://[^ \"<>]+"; N = "[0-9]+"
    START = "^START mode=(paddle env=(sandbox|live) webhook-port=" N " |fake )port=" N " admin-port=" N \
      " public-url=" U " site-url=" U " release-url=(" U "|\\(local downloads/\\))" \
      " mail=(cloudflare api=" U " from=[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+|file)" \
      " otp-limit=" N "s/" N "ph otp-starts-max=" N " max-req-time=[0-9a-z]+s log-max-bytes=" N \
      " assets=[^ ]+( \\(missing\\))? ttl=" N "s otp=" N "s pid=" N " data=[^ ]+$"
  }
  function cls(s) { if (match(s, "^" CLS)) return substr(s, 1, RLENGTH); return "" }
  {
    line = $0
    sub(/^trunifact[ ]*\| /, "", line)          # compose 的前綴（有的話）
    if (line ~ /\r$/) sub(/\r$/, "", line)
    out = ""
    if (match(line, TS)) {
      ts = substr(line, 1, RLENGTH); m = substr(line, RLENGTH + 1)
      if (m ~ START) out = line
      else if (m ~ /^KEYPAIR generated [A-Za-z0-9_.\/-]+$/) out = line
      else if (m ~ /^KEYFILE perms=600 [A-Za-z0-9_.-]+$/) out = line
      else if (m == "KEYFILE perms skipped (no POSIX permissions on this file system)") out = line
      else if (m ~ /^KEYFILE perms failed /) { c = cls(substr(m, 22)); if (c != "") out = ts "KEYFILE perms failed " c " (訊息不顯示)" }
      else if (m ~ /^LOAD subscriptions=[0-9]+ orders=[0-9]+( dropped-unpaid-orders=[0-9]+)?$/) out = line
      else if (m ~ /^PADDLE env=(sandbox|live) api=https:\/\/[A-Za-z0-9.-]+ price=[A-Za-z0-9_]+ destination=[A-Za-z0-9_]+ portal=[^ ]+ seen-events=[0-9]+ start-limit=[0-9]+pm\/[0-9]+ps window=[0-9]+s$/) out = line
      else if (match(m, "^SYNC " D D D D "-" D D "-" D D "T" D D ":" D D ":" D D "(\\.[0-9]+)?Z (startup|admin) listed=[0-9]+ created=[0-9]+ changed=[0-9]+ unchanged=[0-9]+ skipped-canceled=[0-9]+ ms=[0-9]+$")) out = line
      else if (m ~ /^SYNC-ERR /)    { c = cls(substr(m, 10)); if (c != "") out = ts "SYNC-ERR " c " (訊息不顯示)" }
      else if (m ~ /^WEBHOOK-ERR /) { c = cls(substr(m, 13)); if (c != "") out = ts "WEBHOOK-ERR " c " (訊息不顯示)" }
      else if (m ~ /^ERR /)         { c = cls(substr(m, 5));  if (c != "") out = ts "ERR " c " (訊息不顯示)" }
      else if (m == "WEBHOOK slow, answered 200 before processing finished") out = line
      else if (m ~ /^WEBHOOK reject (MISSING_HEADER|MALFORMED|TIMESTAMP_OUT_OF_RANGE|SIGNATURE_MISMATCH|ERROR) bytes=[0-9]+$/) out = line
      else if (m ~ /^START-THROTTLED (source|total) retry_after=[0-9]+$/) out = line
    }
    else if (line == "entrypoint: 收到停止訊號") out = line
    else if (line ~ /^entrypoint: 伺服器或轉埠的程序結束了（exit [0-9]+），停止整個容器$/) out = line
    else if (match(line, /^Exception in thread "[A-Za-z0-9_ -]*" /)) { h = substr(line, 1, RLENGTH); c = cls(substr(line, RLENGTH + 1)); if (c != "") out = h c " (訊息不顯示)" }
    else if (line ~ /^Caused by: /) { c = cls(substr(line, 12)); if (c != "") out = "Caused by: " c " (訊息不顯示)" }
    else if (line ~ /^\tat [A-Za-z0-9_.$\/<>-]+\((Native Method|Unknown Source|[A-Za-z0-9_.$-]+(:[0-9]+)?)\)$/) out = line
    else if (line ~ /^\t\.\.\. [0-9]+ more$/) out = line
    if (out != "") print out; else hidden++
  }
  END { print "（另有 " hidden " 行可能含客戶資料或無法判斷，沒有顯示）" }
  '
}

# 從容器裡連一個固定網址，只印 HTTP 狀態碼（不印內容：/admin/state 有客戶的 email 和授權碼）。
ls_code() {
  c=$(docker exec trunifact curl -s -o /dev/null --max-time 10 -w '%{http_code}' "$2" 2>/dev/null) || true
  case "$c" in
    [0-9][0-9][0-9]) ;;
    *) c="連不到" ;;
  esac
  echo "$1 $c"
}

case "${1:-}" in
  deploy)
    git pull --ff-only
    docker compose restart qilinfish-web cloudflared
    ;;
  deploy-build)
    git pull --ff-only
    docker compose up -d --build
    docker compose restart cloudflared
    ;;
  status)
    docker compose ps
    ;;
  logs)
    n="${2:-50}"
    case "$n" in
      [0-9]|[0-9][0-9]|[0-9][0-9][0-9]) ;;
      *) echo "logs: N 必須是 1 到 500 的數字" >&2; exit 2 ;;
    esac
    [ "$n" -le 500 ] || n=500
    docker compose logs --tail="$n" qilinfish-web
    ;;
  ls-status)
    [ $# -eq 1 ] || { echo "ls-status 不接受參數" >&2; exit 2; }
    cd license-server/deploy
    docker compose ps
    ;;
  ls-deploy)
    [ $# -eq 1 ] || { echo "ls-deploy 不接受參數" >&2; exit 2; }
    git pull --ff-only
    cd license-server/deploy
    docker compose build
    docker compose up -d
    ;;
  ls-logs)
    [ $# -le 2 ] || { echo "ls-logs 只接受一個數字 N" >&2; exit 2; }
    n="${2:-50}"
    case "$n" in
      [1-9]|[1-9][0-9]|[1-9][0-9][0-9]) ;;
      *) echo "ls-logs: N 必須是 1 到 500 的數字" >&2; exit 2 ;;
    esac
    [ "$n" -le 500 ] || n=500
    cd license-server/deploy
    # 先收進變數：compose 失敗時（例如還沒有 deploy/.env）set -e 在這裡停下並回它的結束碼，不會被管線蓋成 0
    raw=$(docker compose logs --no-color --tail="$n" trunifact)
    printf '%s\n' "$raw" | ls_filter
    ;;
  ls-check)
    [ $# -eq 1 ] || { echo "ls-check 不接受參數" >&2; exit 2; }
    ls_code "admin-state" "http://127.0.0.1:18082/admin/state"
    ls_code "subscribe" "http://127.0.0.1:18080/subscribe"
    ;;
  *)
    echo "允許的動作：deploy | deploy-build | status | logs [N] | ls-status | ls-deploy | ls-logs [N] | ls-check" >&2
    exit 2
    ;;
esac
```

這個限制擋的是「直接在伺服器上下任意指令」。它擋不住 repo 的內容：`deploy` 部署的就是 `main` 上的東西，
而 `docker-compose.yml` 和 `Dockerfile` 都在 repo 裡，所以 push 之前要看過 diff。
`ls-deploy` 也一樣：`license-server/` 底下的程式、`deploy/compose.yml` 和 `deploy/Dockerfile` 在 push 之前都要看過 diff，
因為新的容器會拿到 `server.env` 的密鑰和客戶資料的 volume。

### 換一台電腦時要重做的設定

1. 系統管理員 PowerShell：`Set-Service ssh-agent -StartupType Automatic; Start-Service ssh-agent`
2. 一般 PowerShell，產生兩把金鑰（各設不同的 passphrase）：
   ```powershell
   C:\Windows\System32\OpenSSH\ssh-keygen.exe -t ed25519 -f "$env:USERPROFILE\.ssh\id_ed25519_contabo_deploy" -C "claude-code-deploy"
   C:\Windows\System32\OpenSSH\ssh-keygen.exe -t ed25519 -f "$env:USERPROFILE\.ssh\id_ed25519_contabo" -C "<你>-personal"
   ```
3. 只把部署金鑰交給 agent：`C:\Windows\System32\OpenSSH\ssh-add.exe "$env:USERPROFILE\.ssh\id_ed25519_contabo_deploy"`
4. `~/.ssh/config` 加兩個 Host。`CONTABO` 寫 `HostName`、`Port`、`User`，再加 `IdentityAgent none`；
   `CONTABO-DEPLOY` 另外加 `IdentityFile ~/.ssh/id_ed25519_contabo_deploy`、`IdentitiesOnly yes`、`BatchMode yes`。
   `IdentityAgent none` 不能省：少了它，Windows 內建的 `ssh.exe`（VS Code Remote-SSH 用的就是它）連 `CONTABO` 時
   會先出示 agent 裡的部署金鑰，伺服器接受後只執行部署腳本，結果是登不進去，
   VS Code 的 log 裡只看到「允許的動作：deploy | …」（2026-12-07 實際發生過）。
5. 登入伺服器，在 `~/.ssh/authorized_keys` 加兩行（部署金鑰那行前面加 `restrict,command="/home/sihaogu/.local/bin/qilinfish-dispatch" `）。
6. 寫本機的 `qilinfish-vps.ps1`。檔案內容只能用 ASCII：Windows PowerShell 5.1 會把沒有 BOM 的 UTF-8 讀壞。
7. 驗收：`qilinfish-vps.ps1 status` 列出兩個容器；
   `C:\Windows\System32\OpenSSH\ssh.exe CONTABO-DEPLOY whoami` 被拒絕並印出允許的動作。

### 撤銷部署金鑰

登入伺服器，刪掉 `~/.ssh/authorized_keys` 裡結尾是 `claude-code-deploy` 的那一行。立即生效，不用重啟任何服務。

### 被鎖在外面時

Contabo 面板（Servers & Hosting → VPS/VDS → More）有三條路，都不經過 SSH：

- **VNC Control**：啟用後要重開機（網站會中斷幾分鐘）；用 VNC 軟體連上後以 `root` 和系統密碼登入主控台。用完要關掉。
- **Rescue System**：開機進救援系統，以 `root` SSH 進去，`mount /dev/sda2 /mnt/`（或 `/dev/vda2`）後改 `/mnt/` 底下的檔案，`reboot` 回正常系統。
- **Reset credentials**：重設 `root` 密碼，伺服器會自動重開機。

---

## 上線一篇彙整資訊

彙整資訊不在 image 裡：`content/` 以唯讀方式掛進容器（`./content:/content:ro`，`ARTICLES_DIR=/content/articles`），
所以上線彙整資訊不用重建 image。

1. **放進彙整資訊包**：一篇彙整資訊是 `content/articles/<slug>/` 一個資料夾（格式見 `README.md`「彙整資訊包」）。
   現在沒有產生新彙整資訊包的做法：CompanyofOne 的 main 已經沒有匯出彙整資訊包的功能（CompanyofOne 的 buyer-standalone D13，程式留在分支 `archive/comfyui-media`）。
   `content/articles/` 裡的四篇是以前從 CompanyofOne 放進來的（提交 a261101 起，之後在這個 repo 改過）。新的彙整資訊怎麼上官網還沒決定（`docs/tracking.md` W2）。
   要配成中英對應的彙整資訊，就在 `content/article-pairs.txt` 加一行，例如 `45eae31e = 51193b5b`（兩邊都是代號）。
2. **本機確認**：`backend/` 下啟動網站，看 `/blog`、`/en/blog` 和彙整資訊頁；彙整資訊包或配對有錯，網站會拒絕啟動並指出哪一篇、哪裡錯。
3. **提交**：看過 `git diff` 後提交、push。
4. **伺服器**：在本機跑部署動作（見「連進伺服器」），不用登入。

```powershell
qilinfish-vps.ps1 deploy          # git pull，重啟 web 和 cloudflared；web 啟動時重新讀所有彙整資訊包
qilinfish-vps.ps1 logs -Lines 50
```

   它在伺服器上做的事等同於：

```bash
cd ~/qilinfish_web
git pull --ff-only
docker compose restart qilinfish-web cloudflared
docker compose logs --tail=50 qilinfish-web
```

`cloudflared` 要一起重啟：它借用 web 容器的網路（`network_mode: "service:qilinfish-web"`），
只重啟 web 的話，cloudflared 會留在舊的網路裡，tunnel 斷線，外面看到 Cloudflare 530。

只有程式（`backend/`）有改時才需要重建 image：`qilinfish-vps.ps1 deploy-build`
（`git pull`、`docker compose up -d --build`，再重啟一次 `cloudflared`）。
重啟後如果容器一直重開，多半是彙整資訊包或 `article-pairs.txt` 有錯，`logs` 會寫哪一篇、哪裡錯。

---

## 驗收

| 檢查項                                   | 怎麼測 |
|------------------------------------------|--------|
| 網站可開                                 | 瀏覽器打開 `https://qilinfish.com` |
| 部落格                                   | `/blog`、`/en/blog` 有新的彙整資訊；彙整資訊頁的圖片與影片能載入 |
| TLS 憑證                                 | 由 Cloudflare 自動發放，瀏覽器顯示鎖頭 |
| 表單寄信                                 | 在 `/contact` 送出 → Gmail 應該幾秒內收到。升級 Spring Boot 之後要再測一次；要做下面的「假的來源 IP 被蓋掉」時，這一項不用另外測 |
| 收信轉發                                 | 直接寄信到 `qilinfish@qilinfish.com` → Gmail 應該收到 |
| 不開公網埠                               | 伺服器 firewall 不用開 80/443 |
| 假的來源 IP 被蓋掉                       | 聯絡表單有次數限制之後測一次，步驟在下面 |

### 假的來源 IP 被蓋掉

網站用 `CF-Connecting-IP` 標頭認來源 IP。這個標頭要由 Cloudflare 填，訪客自己送的要被蓋掉，
否則每換一個假 IP 就能多送 5 封。

這個測試會寄出 5 封真的信到 Gmail（沒有蓋掉時是 6 封），第一封也同時完成上面的「表單寄信」。
一小時內從同一個網路送過聯絡表單的話，先等滿一小時再測，否則前 5 個數字裡就會出現 `429`，看不出結果。
測完以後，你的 IP 一小時內不能再送表單，全站一小時 20 封的額度也用掉 5 封。

1. 在自己的電腦打開 PowerShell，貼上這三行（前兩行送 5 封一般的信，第三行再送一封，帶一個假的 IP）：

   ```powershell
   $f = @('--data-urlencode','name=cf-test','--data-urlencode','email=qilinfish@gmail.com','--data-urlencode','subject=cf-test','--data-urlencode','message=CF-Connecting-IP test')
   1..5 | ForEach-Object { curl.exe -4 -s -o NUL -w "%{http_code}`n" @f https://qilinfish.com/contact }
   curl.exe -4 -s -o NUL -w "%{http_code}`n" -H "CF-Connecting-IP: 203.0.113.9" @f https://qilinfish.com/contact
   ```

2. 看印出的 6 個數字。前 5 個應該是 `200`，Gmail 收到 5 封主旨含 `cf-test` 的信。
3. 第 6 個應該是 `429`。這表示 Cloudflare 用你真的 IP 蓋掉了假的，第 6 封算在你的 5 封裡。
4. 第 6 個是 `200` 就是沒有蓋掉，Gmail 會收到第 6 封。不要再送，直接回報。
   前 5 個裡有 `429`，表示一小時內已經送過表單：等滿一小時，從第 1 步重做。
   印出 `200`、`429` 以外的數字時，也不要再送，回報那幾個數字。

---

## 後續

- **關閉 SSH 密碼登入（未決，2026-12-07 決定先不關）**：伺服器目前同時接受金鑰和密碼。要關的時候照這個順序：
  1. 先演練救援：啟用 VNC、實際以 `root` 密碼登入一次（「關掉 SSH 密碼後 VNC 仍可用密碼登入」Contabo 沒有明寫，要親手驗證）。
  2. 保留一條已登入的連線全程不關。
  3. 新增 `/etc/ssh/sshd_config.d/00-hardening.conf`，寫 `PasswordAuthentication no` 和 `KbdInteractiveAuthentication no`
     （sshd 採用先讀到的值，檔名要排在其他 drop-in 前面；兩個都要關，否則密碼還能從後者進來）。
  4. `sudo sshd -t`，再 `sudo sshd -T | grep -iE 'passwordauth|kbdinteractive'` 看實際生效的值，然後 `sudo systemctl reload ssh`。
  5. 另開新視窗：金鑰要能登入，`ssh -o PubkeyAuthentication=no CONTABO` 要被拒絕。兩者都對才關舊連線；不對就在舊連線刪掉那個檔案再 reload。
- **`deploy` 不會套用 `.env` 的修改（已知限制，2026-12-07）**：`.env` 只在容器建立時讀一次，`docker compose restart` 不會重讀。
  改了 `.env` 之後要跑 `deploy-build`（2026-12-07 修正 `MAIL_HOST` 時就是這樣套用的）。
  要讓 `deploy` 也能套用，得把伺服器端腳本的 `restart` 改成 `docker compose up -d --force-recreate`，尚未決定。
- **部署金鑰重開機後是否仍在 ssh-agent 裡（未驗證，2026-12-07）**：重開這台電腦後跑 `qilinfish-vps.ps1 status`。
  失敗的話重新 `ssh-add` 一次，並把「每次開機要重新加入」寫回「連進伺服器」。
- **加入 DB**：把 `application.yml` 的 datasource 區塊解註，移除 `autoconfigure.exclude` 兩行；compose 加一個 `mysql:` service。
  另外要拿掉 `pom.xml` 裡 `spring-boot-starter-data-jpa` 和 `mysql-connector-j` 的 `<optional>true</optional>`：Spring Boot 4 預設不會把 optional 依賴打包進 jar
- **Cloudflare Access** 鎖後台：未來若加 admin 介面，可在 Tunnel 對應 hostname 開 Access policy（社群帳號 / OTP / SSO）
- **Logs / Metrics**：可加 Loki + Grafana 或直接接 Cloudflare Logpush
