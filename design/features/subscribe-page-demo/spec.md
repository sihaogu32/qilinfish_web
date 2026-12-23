# 訂閱頁的操作示範（subscribe-page-demo）規格

- 狀態：SP1–SP4 已完成（2026-12-22 驗收，提交 9ba716b、79d9bb3、1c601d4、43adb85）；SP5（上線）已完成（2026-12-22，線上是提交 a735ec2），重新提交 Paddle 等還沒有做的事在 `docs/tracking.md` TR187。2026-12-22 使用者核准規格、票單和路徑，同日指示啟動隊友完成（D14）
- 票單：`design/features/subscribe-page-demo/tickets.md`
- 來源：Paddle 2026-12-22 第二次退回網域 `trunifact.qilinfish.com`；`docs/tracking.md` TR187
- 原型：2026-12-22，四版靜態頁和一次伺服器複本的頭尾實測（`license-server` 的自測基準 429 項，改後 457 項，全過）
- 取代：`design/features/subscribe-page-description/spec.md` 行為 2 的說明區塊內容和 F2（區塊放在方案框上面）
- 寫法說明：〔W 詞〕是被換掉的那個詞（U+6587 U+7AE0）。2026-12-22 wording-zero 把兩個 repo 裡的這個詞清成 0 次，這份文件引用舊句子的地方寫成〔W 詞〕

## 目標

只打開 `trunifact.qilinfish.com` 的人，在選方案那一頁看得到 Trunifact 怎麼操作、每一區做什麼、付款後拿到什麼。對外的頁面和信不再把腦力激盪區的產出叫〔W 詞〕。

## 行為

1. 選方案頁（`/subscribe`、`/en/subscribe`）由上到下：標題、方案框和按鈕、說明區塊。
2. 說明區塊有三段操作示範（學習區 7 步、資料區 5 步、腦力激盪區 8 步），資料全部虛構；每段後面是那一區的功能說明；再來是「包含什麼、不包含什麼」「系統需求」「付款之後」、價格、取消、退款。（2026-12-23 起，「每段後面是那一區的功能說明」由 `design/features/subscribe-page-trim/spec.md` 取代：那份規格的 D1–D3 刪掉這些說明。）
3. 區塊的文字逐字照 `design/features/subscribe-page-demo/prototype/subscribe-zh.html` 和 `subscribe-en.html`。
4. 中文頁全部中文；英文頁除了語言切換的連結，沒有中日韓字元。
5. 關掉 JS 或設定減少動態效果時，20 步全部靜態顯示。
6. 首頁截圖中英各一張，由訂閱伺服器送出；截圖上沒有真實的紀錄。
7. 選方案頁、結帳頁、`/pay`、下載說明頁和它們的圖片，HEAD 的狀態碼和標頭與 GET 相同，沒有內容。其他路徑的 HEAD 照舊回 404。
8. 結帳頁、付款完成頁、頁尾三個政策連結不變。
9. 服務條款、隱私權政策（中、英）和 `license-server/OPERATIONS.md` 的信件範本沒有〔W 詞〕／article 指腦力激盪區的產出：用字照 D11–D13 和下面的表。

| 位置 | 現在 | 改成 |
|---|---|---|
| 服務條款第 1 節第 2 段（中） | …協助你研究、撰寫和查核〔W 詞〕。 | …協助你把主題拆成問題，找出各方說法，再一筆一筆回到原始頁面核對。 |
| 服務條款第 1 節第 2 段（英） | …it helps you research, write and check articles. | …it helps you break a topic into questions, find what different sources say, and then verify each claim against the original page, one by one. |
| 隱私權政策「查核時」那一項（中） | 查核時，Trunifact 會直接打開〔W 詞〕引用的來源網頁； | 查核時，Trunifact 會直接打開研究找到的來源網頁； |
| 隱私權政策「查核時」那一項（英） | When checking an article, Trunifact opens the cited source pages directly; | When fact-checking, Trunifact opens the source pages found in research directly; |
| 其餘各句的〔W 詞〕（存著的、匯出的、歸你所有的） | 〔W 詞〕／article(s) | 彙整資訊／compiled information |

## 不做

生圖和 AI 改寫的說明、回 Paddle 的信、官網產品頁的示範（W8）、三份政策頁搬到訂閱網域、app 的畫面和提示詞（`CompanyofOne`，另一份規格）、網址 `/articles/…`（`CompanyofOne` TR192）。

## 決策清單

| 編號 | 內容 | 由誰決定 | 日期 |
|---|---|---|---|
| D1 | 選方案頁加用假資料模擬的操作示範 | 使用者 | 2026-12-22 |
| D2 | 示範的資料全部虛構；每頁只用一種語言 | 使用者 | 2026-12-22 |
| D3 | 方案框移到說明上面 | 使用者 | 2026-12-22 |
| D4 | 修 HEAD 回 404 | 使用者 | 2026-12-22 |
| D5 | 「用途」寫學習區、腦力激盪區、資料區 | 使用者 | 2026-12-22 |
| D6 | 示範框用 app 的配色 | 使用者 | 2026-12-22 |
| D7 | 這一輪只做訂閱頁，官網產品頁列入追蹤（W8） | 使用者 | 2026-12-22 |
| D8 | 三份政策頁留在 `qilinfish.com`，不動位置 | 使用者 | 2026-12-22 |
| D9 | 新寫的句子照原型第四版的樣子用，不再改；例外只有 D11–D13（2026-12-23 起，四段功能說明和引言第二句由 `design/features/subscribe-page-trim/spec.md` D1–D3 取代，已刪掉） | 使用者 | 2026-12-22 |
| D10 | 生圖和 AI 改寫不寫上頁面；回 Paddle 的信不動 | 使用者 | 2026-12-22 |
| D11 | 腦力激盪區驗收後可以匯出的結果叫「彙整資訊」，英文 compiled information；頁面上的〔W 詞〕照改 | 使用者 | 2026-12-22 |
| D12 | 使用者在腦力激盪區建立的東西叫「主題」（New topic）；「建立〔W 詞〕時選定」寫成「建立主題時選定」 | 使用者 | 2026-12-22 |
| D13 | 其他地方還寫〔W 詞〕的全部一併改；中文介面的「成品」也叫「彙整資訊」；服務條款第 1 節和隱私權政策「查核時」那一項的用字如行為 9 的表 | 使用者 | 2026-12-22 |
| D14 | 分兩段：先做這個 repo（Paddle 看得到的），再做 `CompanyofOne`。啟動 agent team（Opus）完成；有疑慮先問 Fable 決斷，Fable 不能決斷才問使用者；過程中確實確認現狀 | 使用者 | 2026-12-22 |

## 實作細節（使用者 2026-12-22 一併核准）

- F1　HEAD 用白名單：`/`、`/subscribe`、`/checkout`、`/pay`、`/download/help`、`/download/help/*`、`/about/*`（比對時已去掉 `/en`）。
- F2　不在白名單的 HEAD 照舊回 404，回應會多一個 `Content-Length` 標頭（舊程式在 HEAD 時寫內容被 JDK 擋下，所以原本沒有）。
- F3　兩份原型頁放在 `design/features/subscribe-page-demo/prototype/`，是區塊文字的依據。
- F4　英文頁的句子編號寫 `[S1]`。
- F5　首頁截圖從 `CompanyofOne` 的 `main`（提交 5112433 之後）用空的資料夾重拍，中文頁拍中文介面、英文頁拍英文介面。
- F6　跨檔案的名稱：區塊 `<div id=about>`；截圖路徑 `/about/home-zh.jpg`、`/en/about/home-en.jpg`，檔在 `license-server/assets/`。
- F7　示範裡照 app 畫面的字，跟 D11–D13：「新建主題」「彙整資訊」。app 自己的畫面在 `CompanyofOne` 那一段才改，兩邊在那一段做完之前會有時間差。
- F8　「你的〔W 詞〕…」這一類講存著的東西的句子，寫「你的彙整資訊…」（訂閱頁和隱私權政策是同一句，使用者 2026-12-22 看過訂閱頁的寫法）。

## 未驗證

- Paddle 模式下 `/pay` 的 HEAD（自測的 HEAD 檢查只在假付款模式跑）。
- hover 和 focus 狀態沒有截圖。
- Paddle 的自動審核用不用 HEAD、退件是不是因為服務條款第 1 節那一句：Paddle 沒有說，都是推論。

## 已知限度

1. Paddle 的信沒有說是哪一項不符，不能保證重新提交會過。
2. 關掉 JS 時頁面約 1 萬 px 高。
3. 說明區塊的價格、台數、用途和官網產品頁的方案表是兩份，改一邊要改另一邊。

## 要使用者去辦的事

上線之後，到 Paddle 後台的 Website approval 重新提交 `trunifact.qilinfish.com`。
