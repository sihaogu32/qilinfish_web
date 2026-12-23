# 訂閱頁刪掉功能說明文字（subscribe-page-trim）規格

- 狀態：ST1 已完成（2026-12-23 驗收，提交 c220ed6）；ST2（上線）已完成（2026-12-23 上線並驗收，線上是提交 cac48c8；量到的結果在 `docs/tracking.md` TR187）。2026-12-23 使用者核准規格、票單和路徑
- 票單：`design/features/subscribe-page-trim/tickets.md`
- 來源：使用者 2026-12-23 的指示
- 取代：`design/features/subscribe-page-demo/spec.md` 行為 2 的「每段後面是那一區的功能說明」，以及 D9 對這四段和引言第二句的約束

## 目標

訂閱頁的三段操作示範後面不再有功能說明文字。

## 行為

1. `/subscribe` 和 `/en/subscribe` 的說明區塊沒有下面四段。每一段整段刪掉，包括段落裡的清單；第 4 段連標題一起刪。

| 段 | 原來的位置 | 中文的第一句 | 英文的第一句 |
|---|---|---|---|
| 1 | 學習區的示範後面（一段文字、4 項清單） | 寫下你想弄懂的事。 | Write down what you want to understand. |
| 2 | 資料區的示範後面（兩段文字） | 上傳你自己的檔案。 | Upload your own files. |
| 3 | 腦力激盪區的示範後面（一段文字、3 項清單） | 腦力激盪區把主題拆成問題，找出各方說法，再一筆一筆回到原始頁面核對。 | The Brainstorming zone breaks a topic into questions, finds what different sources say, and then verifies each claim against the original page, one by one. |
| 4 | 第 3 段後面（標題、找／取／對 3 項） | 標題：原文由程式取下，不是 AI 寫的<br>第 1 項：找：AI 找出哪一句和你的問題有關。 | 標題：The program takes the source text. The AI does not write it.<br>第 1 項：Find: The AI finds which sentence is about your question. |

   第 1 段的第一句和開頭說明的第二句，前幾個字相同（「寫下你想弄懂的事。」／ Write down what you want to understand.）。開頭說明的那一句留著。第 1 段的下一句是「程式先起草一份結構，列出要回答哪些問題；…」／ The program first drafts a structure that lists the questions to answer; …，用這一句分辨。

2. 引言只剩一句。
   - 中文：下面三段示範用虛構的資料，照 Trunifact 的畫面和步驟一步一步演。
   - 英文：The three walkthroughs below use made-up data and follow Trunifact's screens and steps one by one.
   - 刪掉的第二句：「每一段後面是這個區塊的功能說明。」／ Each one is followed by a description of that zone's functions.
3. 其他不變：方案框、三句開頭說明、首頁截圖、三段示範共 20 步、「包含什麼、不包含什麼」、「系統需求」、「付款之後」、價格、取消、退款、頁尾。

## 不做

- 示範框裡的字。示範框裡有和被刪文字相近的句子，這些留著。例如資料區示範的「收文字檔、有文字層的 PDF…」，和腦力激盪區第 5 步的「找不到原文的說法不算證據，另外列出原因。」
- 官網產品頁（`docs/tracking.md` W8）。
- 樣式表裡沒有用到的規則。
- 回 Paddle 的信。

## 決策清單

| 編號 | 內容 | 由誰決定 | 日期 |
|---|---|---|---|
| D1 | 訂閱頁刪掉四段：學習區、資料區、腦力激盪區各自示範後面的功能說明，以及「原文由程式取下，不是 AI 寫的」的找、取、對（含標題） | 使用者 | 2026-12-23 |
| D2 | 英文頁對應的四段一起刪 | 使用者 | 2026-12-23 |
| D3 | 引言只刪第二句「每一段後面是這個區塊的功能說明。」和英文對應句（Each one is followed by a description of that zone's functions.）；第一句不動 | 使用者 | 2026-12-23 |
| D4 | 票單清單有一張「上線」，使用者說了才做 | 使用者 | 2026-12-23 |
| D5 | 規格、票單和路徑核准；啟動 agent team（Opus）完成；有疑慮先問 Fable 決斷，Fable 不能決斷才問使用者；過程中確實確認現狀 | 使用者 | 2026-12-23 |

## 實作細節（採預設）

- F1　`design/features/subscribe-page-demo/prototype/` 的兩個 HTML 跟著改。這樣 `LicenseServer.java` 註解裡的「文字逐字照原型」仍然成立。
- F2　`SelfTest.java` 加 `[ST1]` 檢查。

## 討論階段的實測（2026-12-23，Fable）

- 做法：把 `license-server` 複製到暫存資料夾，照 D1–D3 改 `ABOUT_ZH`、`ABOUT_EN`，跑 `test.ps1`。
- 結果：`SELFTEST 全部通過`。六段是 197、13、19、32、147、51 項通過，失敗 0。
- 中文區塊少約 2,100 位元組，英文區塊少約 2,600 位元組。

## 未驗證

- 刪掉這四段會不會影響 Paddle 的審查：不能驗證。

## 已知限度

1. Paddle 沒有說退件是哪一項不符。

`CONTEXT.md` 沒有術語改變。這一輪不需要 ADR。
