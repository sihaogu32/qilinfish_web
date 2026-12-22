# 彙整資訊閱讀版面同步（reading-layout-sync）規格

- 狀態：已完成（2026-12-14 驗收，提交 dcbca71；CompanyofOne eada864、46a1e67）。F1–F3 隨驗收報告提給使用者，同日驗收。
- 票單：`design/features/reading-layout-sync/tickets.md`
- 追蹤：CompanyofOne `docs/tracking.md` TR130（這一輪結案）
- 前幾輪：CompanyofOne 的 `design/features/ui-redesign/`（UR10、UR11、UR12 做出閱讀版面，提交 2c18bea、015adcc、dac6d9c）；這個 repo 的 `design/features/product-plans/` F7（量到兩份 CSS 差 191 行，留給使用者另外決定）

## 目標

官網彙整資訊頁 `/blog/{slug}` 使用和 Trunifact 成品頁相同的閱讀版面。兩個 repo 的 `qilinfish.css` 逐字相同，`qilinfish.js` 也逐字相同。

## 範圍

- **qilinfish_web：** `backend/src/main/resources/static/css/qilinfish.css`、`backend/src/main/resources/static/js/qilinfish.js`、3 個範本的版本字串、`BlogControllerTest` 的 2 個斷言、這份規格和票單。
- **CompanyofOne：** `content/assets/css/qilinfish.css`（加 4 行）、`docs/tracking.md`（TR130 結案）。
- **不改：** CompanyofOne 的 `content/assets/js/qilinfish.js`、Trunifact app 的程式、其他範本、VPS。

## 現況（2026-12-14 讀檔與原型實測，qilinfish_web 7591f8b、CompanyofOne 9f35fe6）

- 兩份 CSS 換行統一後：CompanyofOne 那一份 1609 行，官網 1418 行；差別只有 CompanyofOne 檔尾多的 191 行（UR10 的 148 行、UR11 的 43 行）。官網那一份沒有對方沒有的行。
- 兩份 JS 換行統一後：CompanyofOne 985 行，官網 884 行，9 段差異。官網獨有的 4 行（第 768、792、801、803 行）都是證據標記 `toggle` 函式的舊寫法。
- 四份檔案都是 CRLF 換行。
- 原型（拋棄式副本，五輪）：
  - 只同步時：只有彙整資訊頁改變；about、products、blog 列表、terms 像素相同；首頁、問卷、畫布版只有動畫雜訊。UR11 的 43 行在官網不生效（官網沒有 `html[data-reader]`）。
  - 只同步時量到三個版面問題：頁首上方那一行在窄螢幕擠成窄欄（同步前英文 320–385 寬就有，同步後 320–400）；頁首文字壓到切換鈕和 AI 標籤（4 篇裡 3 篇，最多 27.6px）；參考資料印出完整網址，390 寬時長網址折成 7 行。
  - 最終組合（同步加 D2、D3、D4 的 4 行）：CSS 1613 行，換行統一成 LF 後 SHA-256 是 `0fd9507cb43536204fae23c7f3eae5c38078a0e7a1a244a99ec24155fcea2cec`。彙整資訊頁 4 篇的重疊掃描（寬 320–1024 每 10px × 視窗高 568、667、780、900，每篇 284 組）全部是 0；頁首上方那一行段內斷字全部是 0；沒有水平捲動；沒有新的 console 錯誤。
  - 測試：官網基準 114 項全過，套最終檔和版本字串後 114 項全過（改 2 個斷言）。CompanyofOne 基準 1473 項（1464 過、0 失敗、9 略過），換成最終 CSS 後數字相同。
  - 快取：官網的 CSS 和 JS 沒有 `Cache-Control`、`ETag`、`Expires`。原型量到 `Last-Modified` 是 1980-02-01，新舊檔相同，帶這個時間去問伺服器回 304。（F3 更正：實作時量到的 `Last-Modified` 是 jar 檔的建置時間，不是 1980。）
- 沒有量過：線上 `qilinfish.com`；VPS 上的容器和 Cloudflare 的快取設定；瀏覽器實際保留舊檔多久（依 HTTP 快取規格推論是長期）；啟動 Trunifact app 產生的成品頁（只用 `data/articles/` 現成的輸出檔加 `data-reader` 模擬）；畫布版的縮放和拖曳。

## 可觀察的行為

- **B1**　官網彙整資訊頁是新的閱讀版面：內文 18px、欄寬 612px、頁首最低高度 558px（視窗高 900 時）、圖表和表格 880px（寬 1440 時）。
- **B2**　官網其他頁面的畫面不變（about、products、blog 列表、問卷、法律頁、畫布版、首頁）。
- **B3**　參考資料每一項的網址顯示一行，超出用省略號。手機和桌機相同。連結照樣可以點、可以用鍵盤聚焦。
- **B4**　頁首上方那一行放不下時，在段和段之間換行，段內不折行。
- **B5**　頁首的文字不會和切換鈕、AI 標籤重疊（寬 320 到 1024、視窗高 568 到 900）。
- **B6**　點證據標記會展開面板；按 Esc 會關閉，焦點回到標記。
- **B7**　系統設定「減少動態效果」時，彙整資訊內容載入後直接顯示，圖表長條是滿的。
- **B8**　兩份 `qilinfish.css` 逐字相同（1613 行）。兩份 `qilinfish.js` 逐字相同（985 行）。
- **B9**　官網載入 CSS 的版本字串（`fragments/layout.html`），和彙整資訊頁、畫布版載入 JS 的版本字串（`blog/article.html`、`blog/map.html`），是 `20261214-reading`。
- **B10**　B3、B4、B5 也作用在 Trunifact 的成品頁（同一份 CSS）。
- **B11**　CompanyofOne `docs/tracking.md` 的 TR130 標成已結案。

## 決策清單

| # | 決定 | 誰 | 日期 |
|---|---|---|---|
| D1 | 同步，新的閱讀版面上官網的彙整資訊頁 | 使用者 | 2026-12-14 |
| D2 | 參考資料的網址行顯示一行加省略號（四版原型裡的 B） | 使用者 | 2026-12-14 |
| D3 | 頁首上方那一行允許換行（三版原型裡的版 1） | 使用者 | 2026-12-14 |
| D4 | 有頁首圖或影片的彙整資訊，頁首上方所有寬度留 64px。代價：標題長的彙整資訊頁首變高（英文一篇在 1440×900 是 558 → 587px） | Fable 提出，使用者核准 | 2026-12-14 |
| D5 | 320 寬時切換鈕蓋住 AI 標籤（同步前就有）：不處理，不列入追蹤 | 使用者 | 2026-12-14 |
| D6 | 這一輪改 3 個範本的版本字串（B9），理由是「現況」量到的快取行為 | Fable 提出，使用者核准 | 2026-12-14 |
| D7 | 實作由 agent team（Opus 5.5）做；有疑慮先由 Fable 決斷，Fable 不能決斷的才問使用者；過程中要確實確認現狀 | 使用者 | 2026-12-14 |

## Fable 決斷（使用者授權，D7）

| # | 決斷 | 日期 |
|---|---|---|
| F1 | 最終的 CSS 以原型產出的檔為準：CompanyofOne 現有那一份依序加 D3、D4、D2 的 4 行（第 1441、1448、1545、1546 行），每一行尾端帶一段英文註解。兩個 repo 寫入同一份位元組。 | 2026-12-14 |
| F2 | 更正行號：F1 和票單 RL1 原本把 D3 那一行寫成第 1447 行，實作時量到是第 1448 行（第 1447 行是原有的 `.bl-date` 規則）。這是抄寫錯誤，最終檔的位元組和雜湊沒有變；規格和票單改成 1448。 | 2026-12-14 |
| F3 | 更正「現況」的快取描述：`Last-Modified` 不是固定 1980。原型從 `target/` 直接啟動 jar 時量到 1980-02-01（jar 裡檔案項目的日期）；實作時把 jar 複製出來再啟動，量到的是 jar 檔的修改時間（基準 12:59:47 GMT、改後 13:11:08 GMT）。兩種啟動方式為什麼不同，沒有驗證；VPS 上的容器回什麼也沒有量。沒有 `Cache-Control`、`ETag`、`Expires` 這一點兩次量到的相同，所以 D6 的理由仍然成立，B9 不變。 | 2026-12-14 |

## 採用的預設（不改變已決定的行為，驗收時列出）

- JS 以 CompanyofOne 那一份為準，整份複製到官網。
- 兩份 CSS、兩份 JS 都維持 CRLF 換行（`sync-qilinfish-css` skill 的做法）。
- 其他範本的 JS 版本字串不動，因為那些頁面的行為沒有變。
- 規格和票單放這個 repo；追蹤留在 CompanyofOne。快照存到 CompanyofOne 的 `.scratch/tickets/<票單>/`。
- 直接在兩個 repo 的工作目錄改，不開 worktree。不碰 `qilinfish_web` 的 `content/articles/09df222c/evidence.json`，也不碰 CompanyofOne `docs/tracking.md` 裡還沒提交的 TR170 那一列（都是使用者自己的改動）。
- 不寫 ADR；決定記在這份清單。

## 停止條件

- 動工時兩個 repo 有新的提交或未提交的改動，碰到這一輪要改的檔案。
- 套上修法後，最終 CSS 的雜湊和原型的不同。
- 要通過驗收就必須改 Trunifact app 的程式或其他範本。

## 不做的事

- 官網靜態檔沒有快取標頭、修改時間固定是 1980 這件事的根本修法。
- 其他範本的 JS 版本字串不一致。
- 320 寬時切換鈕蓋住 AI 標籤（D5）。
- VPS 部署、線上網站的檢查。

## 驗收方式

| # | 量什麼 | 預期 |
|---|---|---|
| V1 | 兩份 CSS、兩份 JS 各用 `cmp` 比 | 都沒有輸出 |
| V2 | 兩份 CSS 換行統一成 LF 後的 SHA-256 和行數 | `0fd9507cb43536204fae23c7f3eae5c38078a0e7a1a244a99ec24155fcea2cec`，1613 行 |
| V3 | 官網測試（`backend`） | 114 項全過 |
| V4 | CompanyofOne 測試（`app`） | 1473 項：1464 過、0 失敗、9 略過 |
| V5 | 本機起官網，彙整資訊頁 4 篇、寬 1440 和 390 的整頁截圖 | 符合 B1、B3、B4 |
| V6 | 彙整資訊頁 4 篇的重疊掃描和段內斷字（寬 320–1024 每 10px × 視窗高 568、667、780、900） | 全部是 0 |
| V7 | 非彙整資訊的 7 種頁面和動工前做像素比對（寬 1440 和 390） | 相同，或只有同一版重拍也會出現的動畫雜訊 |
| V8 | 彙整資訊頁和畫布版的原始碼 | CSS 的網址帶 `v=20261214-reading`；JS 的網址帶 `v=20261214-reading` |
| V9 | 點證據標記、按 Esc；模擬「減少動態效果」 | 符合 B6、B7 |

不量並在驗收報告寫明：線上網站、VPS、Cloudflare 的快取、啟動 Trunifact app 產生的成品頁。
