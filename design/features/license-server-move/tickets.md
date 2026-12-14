# 訂閱伺服器搬到 qilinfish_web（license-server-move）票單

- 規格：`design/features/license-server-move/spec.md`（行為 B1–B18、決定 D1–D12、驗收 V1–V7）
- 狀態：LM1–LM4 已完成（2026-12-14 驗收，提交 qilinfish_web efacbcc、CompanyofOne b4d0798）
- 快照：每張做完就存一份到 CompanyofOne 的 `.scratch/tickets/<票單>/`（改過的檔案和證據 log）

| 票單 | 一個可觀察的行為 | 行為 | 驗收 | 相依 | 狀態 |
|---|---|---|---|---|---|
| LM1 | 伺服器在新位置跑得起來，自測和 sandbox 模式都通過 | B1、B2、B4、B7 | V1、V5、V7 | 無 | 已完成（2026-12-14 驗收，提交 efacbcc） |
| LM2 | 容器從新位置起來，官網的部署指令不受影響 | B3、B5、B6、B8 | V2、V3 | LM1 | 已完成（2026-12-14 驗收，提交 efacbcc） |
| LM3 | `build.ps1` 從旁邊的 repo 取公鑰做出安裝檔 | B10–B14 | V4 | LM1 | 已完成（2026-12-14 驗收，提交 CompanyofOne b4d0798） |
| LM4 | CompanyofOne 沒有舊資料夾，文件和術語指到新位置 | B9、B15–B18 | V6、V7 | LM2、LM3 | 已完成（2026-12-14 驗收，提交 CompanyofOne b4d0798、qilinfish_web efacbcc） |

## LM1 伺服器在新位置跑得起來

狀態：已完成（2026-12-14 驗收，提交 efacbcc）

**範圍**

- 先在舊位置跑一次 `test.ps1`，記下各段的項目數（V1 的基準）。
- 把 CompanyofOne `tools/license-server/` 進版控的 32 個檔案複製到 `qilinfish_web/license-server/`，逐檔比對雜湊。
- `qilinfish_web/.gitignore` 加 `.scratch/`。
- `start-paddle.ps1` 第 14 行、`stop-paddle.ps1` 第 7 行：預設值改成 `'..\.scratch\paddle-sandbox.env'`。
- `license-server/README.md`：路徑和憑證檔預設位置改成新的。
- 本機搬動：`tools\license-server\data\` → `qilinfish_web\license-server\data\`；`CompanyofOne\.scratch\paddle-sandbox.env` → `qilinfish_web\.scratch\paddle-sandbox.env`。

**驗收步驟與預期證據**

1. V1：新位置 `test.ps1` 全部通過，各段項目數等於基準。
2. V5：不帶 `-EnvFile` 跑 `start-paddle.ps1`，log 有 `PADDLE env=sandbox` 和 Paddle API 200；`stop-paddle.ps1` 後程序和 port 放掉。
3. V7：`git status --short` 和 `git add -A --dry-run` 都沒有 `data/`、`.scratch/`。
4. 搬過去的 `keys\server-public.b64` 雜湊和搬家前相同。

**停止條件**：新位置的自測結果和基準不同；要改 `LicenseServer.java` 或 `SelfTest.java` 才會過。

## LM2 容器從新位置起來，官網的部署指令不受影響

狀態：已完成（2026-12-14 驗收，提交 efacbcc）

**範圍**

- `license-server/OPERATIONS.md`：VPS 步驟改成 `git pull` 和 `~/qilinfish_web/license-server/deploy`；cron 那一行跟著改；拿掉 `scp` 到 `~/trunifact/` 的步驟。
- `license-server/deploy/compose.yml`：只改檔頭註解的路徑（F1）。
- `README.md` 目錄樹加一行；`DEPLOY.md` 加一行指到 `license-server/OPERATIONS.md`。
- `deploy/` 裡其他檔案的註解若寫了 `~/trunifact/` 的路徑，一併列出，改註解，不改指令的行為。

**驗收步驟與預期證據**

1. V2：在 `license-server\deploy` 用範例設定建映像檔、起容器；`/subscribe` 回 200；`docker network inspect` 看得到容器在官網的 network 上。
2. V3：伺服器容器在跑和不在跑兩種情況，官網的 `docker compose ps`、`up -d --build qilinfish-web`、`restart qilinfish-web` 都正常。不起 `cloudflared`（F2）。
3. `git diff --stat` 顯示 `compose.yml` 只有註解行改動；`docker compose config` 前後的輸出相同。
4. 測完移除本機建的容器、映像檔、volume、network，列出移除前後的 `docker ps -a`、`docker volume ls`。

**停止條件**：要改 `Dockerfile` 或 `compose.yml` 的定義才起得來；範例設定起不來而且需要真的密鑰。

## LM3 `build.ps1` 從旁邊的 repo 取公鑰做出安裝檔

狀態：已完成（2026-12-14 驗收，提交 CompanyofOne b4d0798）

**範圍**

- CompanyofOne `tools/installer/build.ps1`：照規格「現況」提到的原型改法（`$serverDir`、找不到就停、額外保護）。
- `tools/installer/README.md` 第 15、44 行附近和 `release.ps1` 第 95 行的訊息：路徑改成新的。

**驗收步驟與預期證據**

1. B10（有金鑰）：真的 repo 上跑 `build.ps1`，不啟動伺服器，做出安裝檔。
2. B14：jar 裡的公鑰等於 `qilinfish_web\license-server\data\keys\server-public.b64`，也等於搬家前的那一把。
3. B10（沒有金鑰）、B11、B12、B13：在暫存資料夾的複本樹上量，各自的訊息和結束碼。
4. `build.ps1` 保持 UTF-8 加 BOM、CRLF。

**停止條件**：要改 `app/` 或安裝檔的內容才做得出來。

## LM4 CompanyofOne 沒有舊資料夾，文件和術語指到新位置

狀態：已完成（2026-12-14 驗收，提交 CompanyofOne b4d0798、qilinfish_web efacbcc）

**範圍**

- 刪除 CompanyofOne `tools/license-server/`（進版控的檔案；`data\` 已在 LM1 搬走）；`.gitignore` 刪掉 `tools/license-server/data/` 那一行。
- CompanyofOne `CONTEXT.md` 加「訂閱伺服器」（B15）；`qilinfish_web` `CONTEXT.md` 加指路（B16）。
- 三份規格標頭的「程式位置」（B17）。
- `docs/tracking.md`：TR151、TR159、TR168 的路徑；TR166 加一項（B18）。TR165 等驗收時移除。

**驗收步驟與預期證據**

1. V6：全文搜尋 `license-server` 的結果逐行分類，沒有分類外的。
2. V7：兩個 repo 的 `git status --short`。
3. 刪除後再跑一次 V1（新位置的自測）和 B10（有金鑰），確認不依賴舊資料夾。

**停止條件**：搜尋到範圍以外、還在使用中的舊路徑。
