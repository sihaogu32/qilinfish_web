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
| `CONTABO-DEPLOY` | `~/.ssh/id_ed25519_contabo_deploy` | Claude Code | 只有下面四個部署動作 |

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

一定要用 Windows 內建的 `ssh.exe`：這台電腦的 `PATH` 上排第一的 `ssh` 是隨 Git 來的另一套，它讀不到 Windows ssh-agent 裡的金鑰，會直接驗證失敗。

### 伺服器端的腳本

裝在 `~/.local/bin/qilinfish-dispatch`（權限 755），**在 repo 外面**——放在 repo 裡的話，改 repo 就能改它。
下面是參考副本；改了這裡不會影響伺服器，要改得登入伺服器手動換檔。

```sh
#!/bin/sh
# Claude Code 的部署金鑰只能執行這支腳本（authorized_keys 的 command=）。
# 允許的動作：deploy | deploy-build | status | logs [N]
set -euf
cd "$HOME/qilinfish_web"
set -- ${SSH_ORIGINAL_COMMAND:-}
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
  *)
    echo "允許的動作：deploy | deploy-build | status | logs [N]" >&2
    exit 2
    ;;
esac
```

這個限制擋的是「直接在伺服器上下任意指令」。它擋不住 repo 的內容：`deploy` 部署的就是 `main` 上的東西，
而 `docker-compose.yml` 和 `Dockerfile` 都在 repo 裡，所以 push 之前要看過 diff。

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

## 上線一篇文章

文章不在 image 裡：`content/` 以唯讀方式掛進容器（`./content:/content:ro`，`ARTICLES_DIR=/content/articles`），
所以上線文章不用重建 image。

1. **匯入文章包**：在 CompanyofOne 匯出，文章包會直接寫進這個 repo 的 `content/articles/<slug>/`（整包覆蓋）。
   要配成中英對應文章，就在 `content/article-pairs.txt` 加一行，例如 `45eae31e = 51193b5b`（兩邊都是文章代號）。
2. **本機確認**：`backend/` 下啟動網站，看 `/blog`、`/en/blog` 和文章頁；文章包或配對有錯，網站會拒絕啟動並指出哪一篇、哪裡錯。
3. **提交**：看過 `git diff` 後提交、push。
4. **伺服器**：在本機跑部署動作（見「連進伺服器」），不用登入。

```powershell
qilinfish-vps.ps1 deploy          # git pull，重啟 web 和 cloudflared；web 啟動時重新讀所有文章包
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
重啟後如果容器一直重開，多半是文章包或 `article-pairs.txt` 有錯，`logs` 會寫哪一篇、哪裡錯。

---

## 驗收

| 檢查項                                   | 怎麼測 |
|------------------------------------------|--------|
| 網站可開                                 | 瀏覽器打開 `https://qilinfish.com` |
| 文章                                     | `/blog`、`/en/blog` 有新文章；文章頁的圖片與影片能載入 |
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
