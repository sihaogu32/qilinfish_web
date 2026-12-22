# 產品頁方案表（product-plans）票單

- 規格：`design/features/product-plans/spec.md`（行為 B1–B15、決定 D1–D15、決斷 F1–F9、驗收 V1–V8）
- 狀態：已完成（2026-12-14 驗收，提交 4b74e2d、598e9f5、aa1023c；CompanyofOne 98699cb、9f35fe6）。獨立驗收 V1–V8 通過，官網測試 114 項、訂閱伺服器自測 240 項全過。
- 快照：每張做完就存一份到 CompanyofOne 的 `.scratch/tickets/<票單>/`（改過的檔案和證據 log）

| 票單 | 一個可觀察的行為 | 行為 | 驗收 | 相依 | 狀態 |
|---|---|---|---|---|---|
| PP1 | 產品頁顯示方案表，按鈕連到訂閱伺服器 | B1–B9、B11 | V1、V3、V4、V5、V6、V7 | 無 | 已完成（2026-12-14 驗收，提交 4b74e2d；CompanyofOne 98699cb） |
| PP2 | 官網容器拿得到訂閱伺服器的網址 | B5、B10 | V8 | PP1 | 已完成（2026-12-14 驗收，提交 598e9f5） |
| PP3 | 文件、術語、追蹤和新的產品頁一致 | B12–B15 | 逐項核對 | 無（TR 的現況描述等 PP1 做完再定稿） | 已完成（2026-12-14 驗收，提交 aa1023c；CompanyofOne 9f35fe6） |

## PP1 產品頁顯示方案表，按鈕連到訂閱伺服器

狀態：已完成（2026-12-14 驗收，提交 4b74e2d；CompanyofOne 98699cb）

**範圍**

- 動工前量基準：官網測試總數和結果；`license-server\test.ps1` 各段項數；兩個 repo 的 `git status`。
- `backend/src/main/resources/templates/products_content.html`：拿掉「怎麼付費」和「階段說明」兩段，加 `section#plans`（F1）。
- `backend/src/main/resources/i18n/products_content.properties`、`products_content_en.properties`：刪 `pc.pay.*`、`pc.stage`、`pc.cta`（F5），加 `pc.plans.*`（B2、B3、B4、F3）。
- `backend/src/main/java/com/qilinfish/website/controller/ProductsController.java`、`backend/src/main/resources/application.yml`：設定值和方案清單（F1、F2、B5、B8）。
- `backend/src/main/resources/static/css/qilinfish.css` 和 CompanyofOne 的那一份：加表格的兩條規則，刪 `.pc-pay*`（F4）；兩份逐字相同（B11）。
- 產品頁的測試：6 個舊斷言改成新行為的斷言（F6）；加一個斷言 B5（模板和控制器沒有 `/subscribe`、`/checkout`、方案代號以外的訂閱伺服器路徑）。

**驗收步驟與預期證據**

1. V1：官網測試全過，總數不少於基準。
2. V3：`license-server/` 沒有任何改動。
3. V4：本機起官網和訂閱伺服器（假付款模式），中英產品頁各真的點一次訂閱按鈕，到方案卡；附每一步的 HTTP 狀態。
4. V5：中英、1280 和 390 的截圖。
5. V6（照 F7）：兩份 `qilinfish.css` 換行統一後的差異，動工前後都只有同一段 191 行；這一輪在兩份加的行和刪的行逐字相同。
6. V7：產品頁原始碼的搜尋結果。

**停止條件**：要改 `license-server/` 才會過；被刪的文案鍵或樣式在範圍以外還有人用。

## PP2 官網容器拿得到訂閱伺服器的網址

狀態：已完成（2026-12-14 驗收，提交 598e9f5）

**範圍**

- `docker-compose.yml`：`qilinfish-web` 的 `environment` 加 `SUBSCRIPTION_SERVER_URL: ${SUBSCRIPTION_SERVER_URL:-https://trunifact.qilinfish.com}`。
- `DEPLOY.md`：環境變數清單加一行。

**驗收步驟與預期證據**

1. V8：`docker compose config` 的輸出裡，`qilinfish-web` 有 `SUBSCRIPTION_SERVER_URL`，沒有設定時是正式網址。
2. 不起容器、不動 VPS；`cloudflared` 不啟動（license-server-move F2）。

**停止條件**：`docker compose config` 需要正式的密鑰才跑得動（那就改用讀檔核對，並在報告寫明）。

## PP3 文件、術語、追蹤和新的產品頁一致

狀態：已完成（2026-12-14 驗收，提交 aa1023c；CompanyofOne 9f35fe6）

**範圍**

- CompanyofOne `CONTEXT.md`：「學習區」「腦力激盪區」各補英文名稱（B12）。
- `qilinfish_web` `CONTEXT.md`：Trunifact 條目（當時用改名前的舊名）的「（名稱暫定）」改成「對外名稱是 Trunifact」（B13）。
- `design/features/content-product/spec.md`、`tickets.md`：標頭各加一行註記（B14、D13）。
- CompanyofOne `docs/tracking.md`：TR169、TR171、TR172（B15）。
- 搜尋兩個 repo 裡還在描述舊產品頁結構的文件（`README.md`、`DEPLOY.md`、其他規格），列出來；已驗收的規格內文不改寫，其他由 Fable 決斷。

**驗收步驟與預期證據**

1. 每一處改動附改動前後的文字。
2. 兩個 repo 全文搜尋「名稱暫定」「怎麼付費」「survey/content」的結果，逐筆說明是歷史敘述、已註記，還是漏改。

**停止條件**：要改已驗收規格的內文才說得通。
