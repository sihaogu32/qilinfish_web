# 官網防濫用與版本更新（site-security）規格

- 狀態：已完成（2026-12-17 驗收，提交 38b1c08、c6273d6）
- 票單：`design/features/site-security/tickets.md`

## 目標

有人一直送聯絡表單時，Gmail 的寄信額度不會被表單用完；官網改用還有免費支援的 Spring Boot。

來由：2026-12-17 的資安掃描。聯絡表單沒有次數限制，每送一次就用 Gmail 寄一封；Gmail 官方寫一天最多 500 封。官網停在 Spring Boot 3.2.5，免費支援在 2024-12-31 結束，帶入的 Tomcat 10.1.20 和 Spring 6.1.6 都在官方公告的弱點範圍內。

## 不在這一輪

部署到 VPS、訂閱伺服器、Cloudflare 的限速規則、換成 Java 21。

## 行為

- **B1**　同一個來源 IP，任何連續一小時內最多接受 5 封留言。IPv6 以前 64 位元算同一個來源，因為一個用戶通常有整段位址。
- **B2**　全部訪客合計，任何連續一小時內最多接受 20 封。
- **B3**　表單格式正確才算次數。寄送失敗也算一次。
- **B4**　到上限時不寄信，回應碼 429，保留訪客填的內容，並顯示：
  - 中文：`這一小時內寄出的訊息已達上限，這則訊息沒有寄出。請直接寫信到 qilinfish@qilinfish.com，您填的內容還留在表單裡。`
  - 英文：`The limit of messages for this hour has been reached, so this message was not sent. Please email qilinfish@qilinfish.com directly. What you typed is still in the form.`
- **B5**　只在記憶體記來源 IP 和時間，滿一小時就定時清除（不等下一次送出），重開機就清空。不記留言內容，不寫進檔案或紀錄檔。
- **B6**　隱私權政策改一句，其他文字不動。`application.yml` 的 `qilinfish.legal.updated` 改成驗收當天的日期。

  | | 改前 | 改後 |
  |---|---|---|
  | 中文 | `我們自己的程式（網站和訂閱伺服器）不記錄你的 IP 位址和瀏覽器資訊。` | `我們自己的程式（網站和訂閱伺服器）不會把你的 IP 位址和瀏覽器資訊寫進檔案或資料庫。你送出聯絡表單時，網站會在記憶體暫存你的 IP 位址和送出時間，最多一小時，只用來限制送出次數、防止濫用。` |
  | 英文 | `Our own programs (the website and the subscription server) do not record your IP address or browser details.` | `Our own programs (the website and the subscription server) do not write your IP address or browser details to a file or database. When you send the contact form, the website keeps your IP address and the time of sending in memory for up to one hour, only to limit how often the form can be sent and to prevent abuse.` |

- **B7**　網站不再解析上傳格式（multipart）的內容。
- **B8**　Spring Boot 升到 4.1.3，Tomcat 指定 11.0.30。除了 B4、B6，每一頁的內容和升級前相同。

## 決策清單

| # | 決定 | 由誰 | 日期 |
|---|---|---|---|
| D1 | 同一個 IP 一小時 5 封 | 使用者 | 2026-12-17 |
| D2 | 全站一小時 20 封。表單被灌滿一整天時，手動寄信約剩 20 封（假設 Google 把兩者合併計算） | 使用者 | 2026-12-17 |
| D3 | 寄送失敗也算一次 | 使用者 | 2026-12-17 |
| D4 | Spring Boot 升到 4.1.3，不選 4.2.0 | 使用者 | 2026-12-17 |
| D5 | 隱私權政策寫明暫存 IP 最多一小時 | 使用者 | 2026-12-17 |
| D6 | B4 的文字、B7、IPv6 以前 64 位元計算、Tomcat 11.0.30 | 助理提案，使用者核准 | 2026-12-17 |
| D7 | 接受錯誤 JSON 的 `timestamp` 寫法改變，不加設定改回來 | Fable 決斷，使用者驗收 SS1 時核准 | 2026-12-17 |
| D8 | 定時清除每 10 秒一次，所以來源 IP 最久留 1 小時又約 10 秒；隱私權政策仍寫「最多一小時」 | Fable 決斷，使用者驗收 SS2 時核准 | 2026-12-17 |

## 原型已經知道的事（2026-12-17）

- 限制次數和升級合在一起可行：123 項自動測試通過；`backend/Dockerfile`（Java 17）建置並跑起來，前 5 次接受、第 6 次 429。
- 升級前後比對 172 個請求，網頁內容相同。接受的差異只有四種：404／405 錯誤 JSON 的 Content-Type 不再帶 charset；同一份 JSON 的 `timestamp` 結尾從 `+00:00` 變成 `Z`，時刻相同（D7）；靜態檔和錯誤回應不再送 `Vary: Origin, Access-Control-Request-*`；編碼錯誤（不是 UTF-8）的表單改回 400，以前會寄出亂碼信。
- 升級主要改 `pom.xml`、`application.yml` 和測試，主程式的 Java 不用改。
- 部署時 `cloudflared` 從 localhost 連進來，所以來源 IP 讀 `CF-Connecting-IP`。沒有 Cloudflare 時這個標頭可以假造。

## 上線時才能驗證

- 用真的 Gmail 收到一封聯絡表單的信。
- Cloudflare 會覆寫訪客自己送的 `CF-Connecting-IP`。
