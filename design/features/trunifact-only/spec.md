# 官網只留 Trunifact（trunifact-only）規格

- 狀態：已完成（2026-12-17 驗收，提交 97cf337、c08271b、7afe599）
- 票單：`design/features/trunifact-only/tickets.md`
- 追蹤：CompanyofOne `docs/tracking.md` TR180（這一輪留下的殘留物）

## 目標

Paddle 的審核員和買家在官網只看到一個產品 Trunifact。

來由：Paddle 的網域審核頁寫，網站上有不經 Paddle 販售的不相關產品，可能影響核准。官網現在有第二個產品（查核產品）、兩份問卷和「也接 Web 開發與專案設計」。

展示方式：本機啟動官網（設了 `LEGAL_NAME`），打開 `/products`、`/about`、四份彙整資訊、`/privacy` 和英文頁，看到下面的行為；打開舊網址，轉到 `/products`。

## 不在這一輪

部署到 VPS、送 Paddle 審核、訂閱伺服器、Trunifact 的程式和匯出規則、彙整資訊包的檔案、共用的 `qilinfish.css` 和 `qilinfish.js`（殘留物列 TR180）、刪除已收到的問卷答案。

## 行為

沒有列出的文字和頁面一律不動。每一項中英文都適用。

- **B1**　`/products` 用 302 轉到 Trunifact 產品頁 `/products/content`（英文 `/en/products` 轉到 `/en/products/content`），網址帶 query string 時也一樣。沒有入口頁，也沒有卡片。導覽列的「產品方案」和關於頁的按鈕照舊連到 `/products`。產品頁本身不變。（2026-12-17 由「留一張卡片」改成這樣，D12）
- **B2**　`/products/verify` 收掉。舊網址用 302 轉到 `/products`（英文轉到 `/en/products`）。
- **B3**　兩份問卷收掉。`/survey`、`/survey/verify`、`/survey/content` 用 302 轉到 `/products`（英文轉到 `/en/products`），網址帶 query string 時也一樣。送出答案（POST）回 405，不存任何資料。
- **B4**　已收到的問卷答案不刪：VPS 的 `qilinfish-data` volume 和 `/data/survey.db` 不動，README 留著匯出的步驟。
- **B5**　關於頁：

  | 位置 | 中文 | 英文 |
  |---|---|---|
  | 「為什麼做這件事」第 4 段 | `所以我們做了 Trunifact，讓 AI 的結果可以被檢查，人要監督也比較省力，出了事也查得到根據。` | `So we built Trunifact, which lets AI results be checked, makes human oversight less laborious, and leaves a basis you can trace when something goes wrong.` |
  | 第 5 段 | 刪除 | 刪除 |
  | 底部按鈕 | `看 Trunifact →`，連到 `/products` | `See Trunifact →`，連到 `/en/products` |
  | 底部小字（也接 Web 開發…） | 刪除 | 刪除 |

- **B6**　網站不顯示彙整資訊的提問框 `.bl-invite`，逐段閱讀和全貌閱讀都一樣。彙整資訊包的檔案不改；「每篇剛好一個提問框、框裡沒有連結」的啟動檢查不變。提問框以外的內容和原檔逐字相同。
- **B7**　隱私權政策改兩處，其他段落不動。`application.yml` 的 `qilinfish.legal.updated` 改成 `2026-12-17`。

  | 位置 | 中文 | 英文 |
  |---|---|---|
  | 第 2 段，問卷那一項 | `問卷（已停止收集）：你以前填的姓名、公司、聯絡方式（email 或電話）和你的答案，以及頁面的語言。` | `Surveys (no longer collected): the name, company, contact details (email or phone) and answers you entered in the past, and the page language.` |
  | 第 4 段，自願填寫那一句 | `聯絡表單是自願填寫的，以前的問卷也是。` | `The contact form is optional, and so were the surveys.` |

- **B8**　網站的任何一頁都沒有連到問卷或查核產品的連結，也沒有接案的文字。隱私權政策對舊問卷的說明除外。
- **B9**　每一頁的頁尾有「聯絡我們」連結，連到 `/contact`（英文「Contact us」，連到 `/en/contact`）。位置在「服務條款 · 隱私權政策 · 退款政策」的右邊。沒有設 `LEGAL_NAME` 時也顯示。原因：`/contact` 原本只有接案那一行連得到，B1、B5 把那一行拿掉了。

會刪除：產品方案入口頁的模板、文字、ViewBinder 和只有它在用的圖片 `content_clean.jpg`；問卷和查核產品頁的程式、模板、文字、測試、SQLite 相依，以及只有它們在用的 13 個圖片和影片（`chat`、`court`、`scene_agent`、`scene_brief`、`scene_explain`、`scene_legacy` 的 jpg 和 mp4，`report_clean.jpg`）。

## 決策清單

| # | 決定 | 由誰 | 日期 |
|---|---|---|---|
| D1 | `/products` 整理乾淨，只留 Trunifact | 使用者 | 2026-12-17 |
| D2 | （已由 D12 取代）`/products` 留一張卡片，不直接轉到產品頁 | 使用者 | 2026-12-17 |
| D3 | 查核產品在別處的痕跡全部收掉，問卷區也收掉 | 使用者 | 2026-12-17 |
| D4 | 關於頁照 B5 的表改 | 使用者 | 2026-12-17 |
| D5 | 網站不顯示彙整資訊的提問框；彙整資訊包和 Trunifact 不改 | 使用者 | 2026-12-17 |
| D6 | 隱私權政策寫明問卷已停止收集，保留舊答案的說明（B7） | 使用者 | 2026-12-17 |
| D7 | 舊網址轉到 `/products`，問卷不再接受送出 | 助理提案，使用者核准 | 2026-12-17 |
| D8 | 已收到的問卷答案不刪 | 助理提案，使用者核准 | 2026-12-17 |
| D9 | `qilinfish.css`、`qilinfish.js` 的問卷樣式和程式、`content/strategy.md` 的舊引用這一輪不清，登記 TR180 | 助理提案，使用者核准 | 2026-12-17 |
| D10 | 啟動 agent team（Opus 5.5）完成；有疑慮先問 Fable 決斷，Fable 不能決斷才問使用者；過程中確實確認現狀 | 使用者 | 2026-12-17 |
| D11 | 每一頁的頁尾加「聯絡我們」連結（B9；整合時發現 `/contact` 沒有入口） | 使用者（照助理建議） | 2026-12-17 |
| D12 | `/products` 直接打開 Trunifact 產品頁（B1），取代 D2。以後有第二個產品時，再把入口頁做回來 | 使用者 | 2026-12-17 |

### Fable 採用的實作預設（不改變上面的決定；驗收報告會列出）

- F1　轉址用 302，不用 301：頁面以後可能回來，301 會被瀏覽器長期記住。
- F2　轉址放在自己的控制器 `RetiredPagesController`。既有測試規定 `ProductsController` 不能出現問卷的網址。
- F3　提問框在讀彙整資訊包時就拿掉，`ArticlePackageModel` 只剩一個 `body`；切開放按鈕的程式全部刪除。
- F4　全貌閱讀在彙整資訊沒有 H2 時，只往下走進 `div`、`section`、`article`。原因：提問框拿掉後，只有一段內文的彙整資訊會被拆進那一段裡面（原型實測）。現有的四份彙整資訊都有 H2，不受影響。

- F5　合併後用 `tools/build_preview.py` 重新產生 `preview.html`，由整合者做。原因：README 規定網站有改動就重新產生；舊檔有收掉的頁面，也會指向已刪除的圖片。產生時不設 `LEGAL_NAME`，法定名稱不進版控。（2026-12-17 TO3 提出，Fable 依 D10 決斷）
- F6　舊網址（B2、B3）照 D7 先轉到 `/products`，再由 B1 轉到產品頁。以後入口頁做回來時，這些網址不用再改。
- F7　預覽檔裡沒有轉址，所以 `tools/build_preview.py` 把連到 `/products` 的連結改成它轉到的頁面，導覽列的「產品方案」在預覽裡才點得開。

## 取代的舊決定

| 規格 | 被取代的部分 |
|---|---|
| content-product | B1–B7、B16–B30 裡和入口頁、查核產品頁、問卷、問卷按鈕有關的行為；D11、D12、D15、D42、D43、D74，以及 D44、D53 裡和這些頁面有關的部分 |
| landing-page | B12（`/products` 的卡片標題和搜尋說明）；D1 裡的「入口不變」，網址 `/products/content` 不變 |
| product-plans | B6 裡「問卷頁照舊打得開」 |
| CompanyofOne 的 site-publish | SP5、SP16 裡「網站把問卷按鈕補進提問框」。「每份彙整資訊剛好一個提問框」不變 |

舊規格的內文不改寫。

## 原型實測（2026-12-17，暫存區，基準 9ccebd1）

下面的數字是在 D12 之前、`/products` 還是一張卡片時量的。D12 的轉址在訪談時另外跑過原型，中英文都正常。

- 改動前 119 個測試；改動後 104 個，全部通過。
- 從首頁走完 33 頁，沒有壞連結，也沒有 B8 列的文字和連結；27 個圖片和影片都載得到。
- 六個舊網址都轉到對應語言的 `/products`；POST `/survey/verify` 回 405。
- 中英四份彙整資訊和全貌閱讀都打得開，沒有提問框。

## 已知天花板

1. Paddle 沒有寫多不相關才算不相關，所以這一輪降低風險，不保證通過審核。
2. 已經印出去或被別的網站引用的問卷網址，會把人帶到 Trunifact 產品頁，頁面不說明問卷已經結束。
3. VPS 上的舊答案沒有自動刪除。隱私權政策寫「不再需要時刪除」，要由使用者手動處理（CompanyofOne TR164）。
