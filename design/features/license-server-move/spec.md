# 訂閱伺服器搬到 qilinfish_web（license-server-move）規格

- 狀態：LM1–LM4 已完成（2026-12-14 驗收，提交 qilinfish_web efacbcc、CompanyofOne b4d0798）
- 票單：`design/features/license-server-move/tickets.md`
- 追蹤：CompanyofOne `docs/tracking.md` TR165（驗收時移除）；留下的項目是 TR151、TR166 (8)(9)、TR168、TR169
- 術語：CompanyofOne `CONTEXT.md` 的訂閱伺服器、訂閱、授權碼、使用憑證、金鑰對、啟用
- 前幾輪（都在 CompanyofOne，決定全部照舊）：`design/features/subscription-install/`、`paddle-checkout/`、`paddle-live/`

## 目標

訂閱伺服器的程式從 CompanyofOne 的 `tools/license-server/` 搬到 `qilinfish_web` 的 `license-server/`。搬完以後，伺服器、容器、安裝檔的行為和搬家前相同。

## 範圍

- **qilinfish_web：** 新增 `license-server/`（32 個進版控的檔案）；`.gitignore` 加 `.scratch/`；`README.md`、`DEPLOY.md`、`CONTEXT.md` 各加一行；這份規格和票單。
- **CompanyofOne：** 刪除 `tools/license-server/`；改 `tools/installer/build.ps1`、`release.ps1`（一句訊息）、`tools/installer/README.md`、`.gitignore`；`CONTEXT.md` 加一條；三份規格的標頭各一行；`docs/tracking.md`。
- **本機不進版控的東西：** `data\` 和 `paddle-sandbox.env` 搬到新位置。
- **VPS：** 不動。`trunifact` 容器還沒建（paddle-live PL8 擱置）。

## 現況（2026-12-09 到 12-10 讀檔與原型實測）

- 來源提交：CompanyofOne `6417bfc`。`qilinfish_web` 在 `43491b4`。
- 複本在新位置跑 `test.ps1`：全部通過，沒有改任何程式。
- `build.ps1` 的改法做過原型：有金鑰、沒有金鑰、旁邊沒有 repo、`-ServerData` 指定，四種都通過。額外保護的分支沒測。
- 憑證檔放 `.scratch\` 做過原型：忽略規則、預設路徑、頭尾接通（Paddle sandbox API 回 200）都通過。
- `qilinfish_web` 現有的 `data/` 規則會忽略 `license-server/data/`；`.env.*` 規則擋不住 `paddle-sandbox.env`，所以要加 `.scratch/`。
- 沒有量過：從新位置建 Docker 映像檔和起容器；真的 `build.ps1` 在改路徑後頭尾跑一次；提交後的行尾。

## 可觀察的行為

### 新位置（qilinfish_web）

- **B1**　`license-server/` 在 repo 最上層，內容和 `6417bfc` 的 `tools/license-server/` 相同，除了 B2、B3、B4、B5 寫明的改動。
- **B2**　`start-paddle.ps1`、`stop-paddle.ps1` 不帶 `-EnvFile` 時，讀 `qilinfish_web\.scratch\paddle-sandbox.env`。`-EnvFile` 照舊有效。
- **B3**　`license-server/OPERATIONS.md` 的 VPS 步驟改成：程式來自 `git pull`，工作目錄是 `~/qilinfish_web/license-server/deploy`，cron 備份的路徑跟著改。不再有 `scp` 到 `~/trunifact/` 的步驟。正式安裝檔的指令（`-ServerData $env:USERPROFILE\trunifact-live`）不變。
- **B4**　`license-server/README.md` 裡的路徑和憑證檔預設位置改成新的。
- **B5**　`license-server/deploy/compose.yml` 的服務、volume、network 定義一個字都不改；只有檔頭註解裡的 VPS 路徑（`~/trunifact/...`）跟著 B3 改（見「Fable 決斷」F1）。官網的 `docker-compose.yml` 不改。
- **B6**　官網的部署指令（`docker compose ps`、`up -d --build`、`restart`）不需要訂閱伺服器的任何設定檔，伺服器容器在不在跑都一樣。
- **B7**　`.scratch/`、`license-server/data/`、`license-server/deploy/server.env` 不會被 `git add`。
- **B8**　`README.md` 的目錄樹多一行 `license-server/`；`DEPLOY.md` 多一行，指到 `license-server/OPERATIONS.md`。

### 舊位置（CompanyofOne）

- **B9**　`tools/license-server/` 不存在。`.gitignore` 的 `tools/license-server/data/` 那一行刪除。
- **B10**　`build.ps1` 不帶 `-ServerData` 時，公鑰讀 `..\qilinfish_web\license-server\data\keys\server-public.b64`。公鑰不在時，從旁邊的 `license-server\` 啟動伺服器產生它，再停掉。
- **B11**　旁邊沒有 `qilinfish_web\license-server\start.ps1` 而且沒給 `-ServerData`：`build.ps1` 停止，訊息說明要把 `qilinfish_web` 放在旁邊，或用 `-ServerData`。
- **B12**　給了 `-ServerData`、那裡沒有公鑰、旁邊也沒有 repo：`build.ps1` 停止並說明（額外保護）。
- **B13**　給了 `-ServerData` 而且那裡有公鑰：照舊，不看旁邊的 repo。
- **B14**　用搬過去的金鑰對做出來的測試安裝檔，jar 裡的公鑰和搬家前相同。

### 文件與術語

- **B15**　CompanyofOne `CONTEXT.md` 新增：
  > **訂閱伺服器**：麒麟魚經營的伺服器。它出訂閱頁和完成頁，收 Paddle 的付款通知，發授權碼，驗完訂閱後派送使用憑證。它和官網是兩個程式。
  > _避免_：license server、授權伺服器（資料夾名稱 `license-server` 是沿用的舊名，不是術語）。
- **B16**　`qilinfish_web` `CONTEXT.md` 新增一行指路：
  > **訂閱伺服器**：程式在這個 repo 的 `license-server/`。訂閱伺服器、授權碼、使用憑證、金鑰對、啟用、安裝識別碼都定義在 CompanyofOne 的 `CONTEXT.md`。訂閱伺服器用的「訂閱」以那邊的定義為準，和這份檔案的「訂閱」不同（CompanyofOne `docs/tracking.md` TR169）。
- **B17**　CompanyofOne 三份規格（`subscription-install`、`paddle-checkout`、`paddle-live`）的標頭各有一行「程式位置」，寫明伺服器已搬到 `qilinfish_web` 的 `license-server/`，文件裡的 `tools/license-server/` 是搬家前的位置。內文提到舊路徑的 12 行（15 處）不改。
- **B18**　CompanyofOne `docs/tracking.md`：TR151、TR159、TR168 裡的路徑改成新位置；TR166 加一項「VPS 上照新的 `OPERATIONS.md` 操作」；TR165 在驗收時移除。

## 決策清單

| # | 決定 | 誰 | 日期 |
|---|---|---|---|
| D1 | 目的地是 `qilinfish_web/license-server/`，最上層，名稱不變 | 使用者 | 2026-12-09 |
| D2 | 兩個 compose 檔分開；`deploy/compose.yml` 原樣搬；官網的 `docker-compose.yml` 不動；VPS 位置 `~/qilinfish_web/license-server/deploy`，用 `git pull`；部署伺服器仍是手動 | 使用者 | 2026-12-09 |
| D3 | `build.ps1` 預設讀旁邊的 repo，找不到就停；`-ServerData` 保留；額外保護採用，實作後要測 | 使用者 | 2026-12-10 |
| D4 | git 歷史用單純複製：一邊一個新增的提交，一邊一個刪除的提交，訊息寫來源提交 `6417bfc` | 使用者 | 2026-12-10 |
| D5 | 已驗收的三輪規格和票單留在 CompanyofOne，舊路徑不改寫，標頭加「程式位置」；未結的追蹤項目改新路徑；`OPERATIONS.md` 和 README 跟著程式改 | 使用者 | 2026-12-10 |
| D6 | 規格和票單放 `qilinfish_web/design/features/license-server-move/`；追蹤留在 CompanyofOne | 使用者 | 2026-12-10 |
| D7 | 術語定義留在 CompanyofOne，補「訂閱伺服器」；`qilinfish_web` 加一行指路 | 使用者 | 2026-12-10 |
| D8 | 不改網站的「訂閱」和 Trunifact 改名前的舊名條目；指路寫明以 CompanyofOne 為準；衝突登記為 TR169 | 使用者 | 2026-12-10 |
| D9 | sandbox 憑證檔放 `qilinfish_web\.scratch\`；`.gitignore` 加 `.scratch/`；`stop-paddle.ps1` 的問題登記為 TR168 | 使用者 | 2026-12-10 |
| D10 | 本機的 `data\` 整個搬到新位置，原位置不留 | 使用者 | 2026-12-10 |
| D11 | 驗收量 V1–V7；不量安裝 exe、`app/` 的 Maven 測試、真的 sandbox 交易；VPS 步驟進 TR166；`README.md`、`DEPLOY.md` 各加一行 | 使用者 | 2026-12-10 |
| D12 | 實作由 agent team 做；有疑慮先由 Fable 決斷，Fable 不能決斷的才問使用者 | 使用者 | 2026-12-10 |

## Fable 決斷（使用者授權，D12）

| # | 決斷 | 日期 |
|---|---|---|
| F1 | `deploy/compose.yml` 檔頭註解第 2 行寫的是舊的 VPS 路徑（`~/trunifact/deploy/`…）。照搬會留下和 B3 相反的說明。只改註解裡的路徑；`name:` 以下的定義不動。 | 2026-12-10 |
| F2 | V3 在本機只起官網的 `qilinfish-web` 服務，不起 `cloudflared`。本機的 `.env` 有正式的通道 token，在本機起 `cloudflared` 會把正式網站的流量接到這台電腦。 | 2026-12-10 |

| F3 | `README.md` 和 `OPERATIONS.md` 裡指到 CompanyofOne 的東西（三輪規格、`tools\installer\`、`app\`、追蹤編號）寫明「在旁邊的 CompanyofOne repo」。 | 2026-12-10 |
| F4 | B12 的檢查移到「啟動訂閱伺服器一次來產生金鑰對」那一行之前，畫面不先印出沒有發生的事。訊息文字不變。 | 2026-12-10 |
| F5 | B14：jar 裡的公鑰比來源檔多一個換行字元，是 `6417bfc` 的 `build.ps1` 就有的寫法；解碼後的金鑰相同，判定符合。 | 2026-12-10 |
| F6 | V2 用假付款模式驗（`--mode fake`，和 paddle-live PL5 當時的驗法相同）。compose 原樣的正式模式用範例值起不來：它要像真的 Paddle key，啟動時會向 Paddle 對帳。正式模式在容器裡的啟動留到 PL8，進 TR166。 | 2026-12-10 |
| F7 | `deploy/` 裡 4 處註解寫了舊位置或「用 scp 複製」（`Dockerfile` 第 2 行、`Dockerfile.dockerignore` 第 1 行、`paddle-live.conf.example` 第 2 行、`.gitattributes`）。只改註解，會執行的行不動。 | 2026-12-10 |

## 採用的預設（不改變已決定的行為，驗收時列出）

- 檔案保留原本的編碼和行尾（`.ps1` 是 UTF-8 加 BOM、CRLF）。
- 順序：量基準 → 新位置加入程式 → 搬 `data\` 和憑證檔 → 改 CompanyofOne → 刪舊資料夾 → 跑驗收。
- V2、V3 在本機建的容器、映像檔、volume、network，測完就移除。
- B11、B12（旁邊沒有 repo）在暫存資料夾的複本樹上量，不把真的 repo 改名。
- 不寫 ADR；決定記在這份清單。

## 停止條件

- 要通過驗收就必須改 `LicenseServer.java`、`SelfTest.java`、`Dockerfile` 或 `compose.yml` 的定義。
- V1 在新位置的結果和基準不同。
- 動工時 `qilinfish_web` 有新的提交或未提交的改動，碰到這一輪要改的檔案。
- 發現範圍以外、提到舊路徑而且還在使用中的檔案。

## 不做的事

- 不改伺服器、安裝檔、Trunifact 的任何行為。
- 不動 VPS，不做 PL8，不處理 paddle-live 報告的缺口甲、乙。
- 不處理 TR168、TR169。
- 不搬 git 歷史，不改寫已驗收文件的內文。
- 不碰 `content/articles/09df222c/evidence.json`（使用者正在改）。

## 驗收方式

| # | 量什麼 | 預期 |
|---|---|---|
| V1 | 新位置跑 `test.ps1` | 全部通過，各段項目數和搬家前的基準相同 |
| V2 | 新位置 `license-server\deploy` 用範例設定建映像檔、起容器 | 容器起來，`/subscribe` 回 200，接上官網的 Docker network |
| V3 | 伺服器容器在跑和不在跑時，官網的 `docker compose ps`、`up -d --build`、`restart`（F2） | 兩種情況都正常 |
| V4 | 真的 `build.ps1`：B10、B11、B12、B13 四種情況 | 各自符合；B14 的公鑰相同 |
| V5 | 新位置跑 `start-paddle.ps1`、`stop-paddle.ps1`，不帶 `-EnvFile` | 讀到憑證，Paddle sandbox API 回 200，停止後程序和 port 放掉 |
| V6 | CompanyofOne 全文搜尋 `license-server` | 只剩 5 份已驗收文件的 12 行（15 處）、三行「程式位置」、`CONTEXT.md` 的避免詞、`build.ps1` 和 installer 文件的新路徑、追蹤的歷史敘述 |
| V7 | 兩個 repo 的 `git status` | 沒有 `data\`、`.scratch\`、`server.env` |

不量並在驗收報告寫明：安裝 exe 和實際啟用、`app/` 的 Maven 測試、真的 sandbox 交易。VPS 上的步驟在 CompanyofOne `docs/tracking.md` TR166。
