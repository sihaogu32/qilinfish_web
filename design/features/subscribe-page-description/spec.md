# 訂閱頁的產品說明（subscribe-page-description）規格

- 狀態：SD1、SD2 已完成（2026-12-22 驗收，提交 957b4e7、7e0f15d）；SD3（上線和重新提交 Paddle）沒有開始，還沒有做的事在 `docs/tracking.md` TR187。2026-12-22 使用者核准規格和路徑，同日指示啟動隊友完成
- 票單：`design/features/subscribe-page-description/tickets.md`
- 來源：Paddle 2026-12-22 的退件信（網域 `trunifact.qilinfish.com`）；`docs/tracking.md` TR187
- 原型：2026-12-22，線上訂閱頁原樣加上區塊，中英各一頁，已截圖
- 被取代：2026-12-22 起，行為 2 的區塊內容和 F2（區塊放在方案框上面）由 `design/features/subscribe-page-demo/` 取代（那份規格的行為 1–3）。這份文件的內文不改寫。

## 目標

只打開 `trunifact.qilinfish.com` 的人，在選方案那一頁就讀得到：Trunifact 是什麼、它是下載的軟體、付款後拿到什麼、價格。

展示方式：打開 `https://trunifact.qilinfish.com/` 和 `/en/`，看到說明區塊在方案框上面；方案框、按鈕、頁尾和現在相同。

## 行為

1. 選方案那一頁（`/`、`/subscribe`、`/en/`、`/en/subscribe`）在標題和方案框之間多一個說明區塊。
2. 區塊由上到下有這些內容，文字逐字如下。

| 項目 | 英文 | 中文 |
|---|---|---|
| 第 1 句 | Trunifact is desktop software for Windows. You download it and run it on your own computer. | Trunifact 是 Windows 的桌面軟體，下載後安裝在你自己的電腦上執行。 |
| 第 2 句 | Write down what you want to understand. Trunifact gathers and organizes the material for you, with the source text attached; you write your own ideas. | 寫下你想弄懂的事。Trunifact 為你網羅、整理資料，附上原文；想法由你自己寫。 |
| 平台 | Platform: A desktop program for Windows computers | 平台：Windows 電腦上的桌面程式 |
| 電腦台數 | Computers: One computer; activating on a new computer stops the old one | 電腦台數：1 台；在新的電腦啟用後，舊的那台停止使用 |
| 用途 | Use: Learning zone, Brainstorming zone | 用途：學習區、腦力激盪區 |
| AI | AI: Not included. Use your own API key or a local model; you pay the AI service directly | AI：不包含。用你自己的 API key 或本機模型；AI 的費用直接付給 AI 服務 |
| 小標 | After you pay | 付款之後 |
| 步驟 1 | We send the license code to the email you used to pay. | 授權碼會寄到你付款時填的 email。 |
| 步驟 2 | Download the Trunifact installer from the link in the email. | 用信裡的連結下載 Trunifact 安裝檔。 |
| 步驟 3 | Run the installer. Open Trunifact and paste your license code to activate it. | 執行安裝檔。打開 Trunifact，貼上授權碼啟用。 |
| 價格 | Price: US$5 per month; the amount you actually pay, including tax, is the amount shown at Paddle's checkout | 價格：每月 US$5；含稅的實際金額以 Paddle 結帳畫面為準 |
| 取消 | Cancel: You can cancel at any time on Paddle's customer page. After you cancel there are no more charges, and you can keep using Trunifact until the end of the current billing period. | 取消：你可以隨時取消：到 Paddle 的客戶頁面取消。取消後不會再扣款，你可以用到這一期結束。 |
| 退款 | Refunds: Within 14 days after any charge, you can ask for the full amount of that charge back, without giving a reason. | 退款：每一次扣款後的 14 天內，你都可以申請退回那一次的全部金額，不需要說明原因。 |
| 連結 | See what Trunifact does → | 看 Trunifact 做什麼 → |

3. 連結連到官網產品頁：英文頁到 `<官網>/en/products/content`，中文頁到 `<官網>/products/content`。
4. 方案框、按鈕、頁首那一行、語言切換、頁尾三個政策連結都不變。
5. 結帳頁、付款完成頁、其他頁都不變。
6. `docs/tracking.md` 的 TR187 更新：記下 2026-12-22 退件、這一輪的修改、重新提交的日期和結果。

## 不做

官網產品頁的文字（它繼續用「您」）、結帳頁、Paddle 後台的設定、回信給 Paddle。

## 決策清單

| 編號 | 內容 | 由誰決定 | 日期 |
|---|---|---|---|
| D1 | 訂閱頁自己加說明區塊；官網介紹、訂閱伺服器賣的分工不變（paddle-live D2 照舊） | 使用者 | 2026-12-22 |
| D2 | 區塊在一句說明、平台、台數、AI、產品頁連結之上，多加：用途、付款之後的三個步驟、價格、取消、退款 | 使用者 | 2026-12-22 |
| D3 | 區塊開頭加第 1 句，用字如行為 2 | 使用者 | 2026-12-22 |
| D4 | 其餘句子用線上現有頁面的文字，樣子照原型 | 使用者 | 2026-12-22 |
| D5 | 啟動 agent team（Opus）完成；有疑慮先問 Fable 決斷，Fable 不能決斷才問使用者；過程中確實確認現狀 | 使用者 | 2026-12-22 |

## 實作細節（採預設）

- F1　中文整段用「你」：從官網產品頁取來的兩句，只把「您」改成「你」。訂閱伺服器自己的頁面都用「你」。
- F2　區塊放在方案框上面。
- F3　只改選方案那一頁。
- F4　產品頁連結的網域用現有的 `--site-url`，不寫死。
- F5　區塊的樣式照原型（14px 字、標籤欄灰色、連結用頁面現有的藍色），不加新顏色。
  （2026-12-27：內文改成 16px；按鈕的移上、按下狀態多兩個較深的藍色和一個淺藍。CompanyofOne 的 `design/features/interface-polish/spec.md` D20、F3。）
- F6　`SelfTest.java` 加檢查：中英兩頁都有區塊、第 1 句、產品頁連結；原有的 `id=plan-early-access` 檢查照舊。
- F7　跨檔案的名稱（程式和自測共用，固定）：區塊是 `<div id=about>`；第 1 句是 `<p class=what id=about-software>`；產品頁連結是 `<a id=about-product href='…'>`。

- F8　區塊的樣式放在新的常數 `ABOUT_CSS`，只有選方案那一頁輸出。加進每一頁共用的 `CSS` 會改到結帳頁的 HTML，違反行為 5（隊友提出，Fable 依 D5 決斷）。
- F9　自測另外檢查：各列的順序和行為 2 的表相同；中文區塊沒有「您」；結帳頁沒有區塊；產品頁連結在換了 `--site-url` 的那一段也正確。

## 實作後的量測（2026-12-22，主 checkout）

- `license-server\test.ps1`：429 項全過，結束碼 0（基準 388 項，加 41 項新檢查）。新檢查在程式沒改時剛好 41 項不過。
- 拿掉區塊和 `ABOUT_CSS` 後，選方案那一頁的 HTML 和改之前逐字相同；中英結帳頁改前改後逐字相同。
- 加了第 1 句之後，英文頁的按鈕在約 990–1034 px（下面原型的 925 px 是加第 1 句之前量的）。
- 沒有驗證：Paddle 模式啟動時的選方案頁（`about()` 沒有依模式分支，只有頁首那一行不同）；線上的頁面（SD3）。

## 原型實測（2026-12-22）

- 拿線上兩頁的 HTML 加上區塊，拿掉區塊後和線上原頁完全相同。
- 兩張截圖文字清楚、沒有截斷、中文沒有亂碼。
- 英文頁的按鈕下移到約 925 px，矮的視窗要捲動才看得到。
- 15 個同類產品購買頁的截圖：14 頁至少寫了平台或付款後拿到什麼其中一項。

## 已知限度

1. Paddle 的信沒有說是哪一項不符，所以不能保證重新提交會過。再被退時，下一步是回那封信，請對方指出缺的項目。
2. 同一段文字現在有兩份：官網產品頁的方案表和這個區塊。價格、台數或用途改變時，兩邊都要改。
3. 沒有找到「Paddle、月訂閱、Windows 桌面程式」三項都符合的同類產品可以對照。

## 要使用者去辦的事

部署到 VPS 之後，到 Paddle 後台的 Website approval 重新提交 `trunifact.qilinfish.com`。
