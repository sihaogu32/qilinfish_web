# 訂閱伺服器資安修補，低度風險（license-security-low）規格

- 狀態：已完成（2026-12-19 驗收，提交 bda95ca、1a6455f、a25ac0e、50150a4、668cf37、6a7903a；LL1 在 `CompanyofOne` 的提交 44b391b）。2026-12-18 起草，使用者同日核准動工
- 票單：`design/features/license-security-low/tickets.md`
- 前一輪：`design/features/license-security/spec.md`（S1–S6、L3，已完成）

## 目標

2026-12-17 的資安掃描剩下的五項低度風險（L1、L2、L4、L5、L6）都處理掉；隱私權政策寫的事和程式做的事一致。

## 不在這一輪

- 部署到 VPS；新的 app 安裝檔（`CompanyofOne` 的 `docs/tracking.md` TR183）。
- 隱私權政策第 8 段「伺服器紀錄檔：…不再需要時刪除。」這一句（D7：等 TR182）。
- `README.md` 第 17 行「SSH 轉埠」那一句（D4）。
- 「沒有訂閱的 email 也回一樣的答案」這個行為不改（`CompanyofOne` 的 `design/features/subscription-install/spec.md` 行為 8；D5）。
- 驗證碼「錯 5 次作廢」不改（D1）。

## 行為

- **B1**（L1、第 4 題；`CompanyofOne` 的 `app/`）　啟用頁的三句訊息和一個標籤改成下表。其他文字不動，伺服器不動。標籤（第 4 列）是輸入驗證碼那一步、email 前面的字；改它是為了讓畫面不再說信已經寄出。

  | | 改前 | 改後 |
  |---|---|---|
  | 中文 1 | `驗證碼已寄到 {r}，10 分鐘內有效。` | `如果這個 email 有訂閱，驗證碼已經寄到 {r}，10 分鐘內有效。沒有收到的話，請確認 email，或先訂閱。` |
  | 英文 1 | `We sent a verification code to {1}. It is valid for 10 minutes.` | `If this email has a subscription, we sent a verification code to {1}. It is valid for 10 minutes. If it does not arrive, check the email address, or subscribe first.` |
  | 中文 2 | `請等 {n} 秒。` | `請等 {n} 秒，或改用方式一的授權碼。` |
  | 英文 2 | `Wait {1} seconds.` | `Wait {1} seconds, or use your license code (Option 1).` |
  | 中文 3 | `驗證碼不對、已經用過或已經過期。請重新寄一次驗證碼。` | `驗證碼不對、已經用過或已經過期。請重新寄一次驗證碼，或改用方式一的授權碼。` |
  | 英文 3 | `The verification code is wrong, already used, or expired. Send a new code.` | `The verification code is wrong, already used, or expired. Send a new code, or use your license code (Option 1).` |
  | 中文 4 | `寄到 {email}。輸入信裡的 8 碼驗證碼：` | `你填的 email：{email}。輸入信裡的 8 碼驗證碼：` |
  | 英文 4 | `Sent to {email}. Enter the 8-character verification code from the email:` | `Your email: {email}. Enter the 8-character verification code from the email:` |

- **B2**（L2）　語言切換連結的網址，開頭連續的 `/`、`\`、tab 和換行（`%09`、`%0A`、`%0D`）只留一個 `/`。`/en//evil.example/x` 那一頁的連結是 `/evil.example/x`，不是 `//evil.example/x`。正常頁的連結不變。（tab 和換行是實作時發現的：瀏覽器解析網址時會先刪掉它們，`/<tab>/evil.example/x` 會連到外站；原型沒有擋到。）
- **B3**（L5）　管理埠的每一個請求都要通過三個檢查，不過就回 403 `{"error":"forbidden"}`，不執行，並在 `requests.log` 寫 `ADMIN-DENY <method> <path>`：
  1. `Host` 標頭等於 `127.0.0.1:<管理埠>` 或 `localhost:<管理埠>`（不分大小寫）。
  2. 沒有 `Origin` 標頭。
  3. `Sec-Fetch-Site` 標頭不是 `cross-site` 也不是 `same-site`。

  檢查排在請求大小檢查之後。手冊的 `docker exec … curl 127.0.0.1:18082/…`、`start.ps1`、`start-paddle.ps1` 和自測的呼叫照常能用。管理埠仍然沒有密碼。
- **B4**（第 5 題）　沒有訂閱的 email 的驗證碼限速紀錄，每 10 秒清一次：最後一次請求超過一小時的 email 從記憶體拿掉。限速的結果不變（60 秒 1 次、一小時 5 次；最多 10,000 個，滿了丟最舊的）。
- **B5**（第 5、7 題）　隱私權政策改下表，其他文字不動。`application.yml` 的 `qilinfish.legal.updated` 改成驗收當天的日期。

  | | 改前 | 改後 |
  |---|---|---|
  | 中文 1（第 2 段） | `<li>用 email 啟用時，你的 email 和我們寄給你的驗證碼。</li>` | `<li>用 email 啟用時，你的 email 和我們寄給你的驗證碼。這個 email 沒有訂閱時，我們不保存它，只在記憶體暫存最多一小時，用來限制索取驗證碼的次數。</li>` |
  | 英文 1 | 對應的那一項 | 句尾加：`If that email has no subscription, we do not store it. We only keep it in memory for up to one hour, to limit how often a code can be requested.` |
  | 中文 2（第 8 段） | `訂閱紀錄每天會做一份加密的備份；資料刪除後，舊的備份裡可能還有副本。` | `訂閱紀錄和處理訂閱的紀錄檔每天會做一份加密的備份；資料刪除後，舊的備份裡可能還有副本。` |
  | 英文 2 | `We make an encrypted backup of the subscription records every day; after your data is deleted, older backups can still contain a copy.` | `We make an encrypted backup of the subscription records and the subscription-handling logs every day; after your data is deleted, older backups can still contain a copy.` |
  | 中文 3（第 9 段） | `<li>訂閱紀錄的每日備份是加密的。</li>` | （刪掉這一項） |
  | 英文 3 | `<li>The daily backups of the subscription records are encrypted.</li>` | （刪掉這一項） |

- **B6**（L4）　`OPERATIONS.md` 第 11 節（刪除一位客戶的資料）不再把 email 當成規則式。比對用固定文字：email 要整欄或整個字相同，識別碼（訂閱編號、授權碼、安裝識別碼、Paddle 編號）要等於一個由英數字和底線組成的字。預覽印出每一個要刪的整行和檔名，操作人逐行看過才刪。最後檢查用固定文字搜尋。申請人是 `ali+ce@gmail.com` 時，`alice@gmail.com` 的資料一行都不會被刪。
- **B7**（L6）　每一份備份裡有一個 `MANIFEST`，記物件名稱（`object=`）和建立時間（`created=`），並算進 `SHA256SUMS`。還原時：
  1. 沒有 `MANIFEST`、物件名稱和下載的檔名不同、或時間格式不對：停止，`/data` 不改，回 1。
  2. 印出備份的建立時間和距今多久，以及一行提示「貯體裡最新的備份應該是昨天 03:15 前後的」。
  3. 從標準輸入讀到 `yes` 才繼續；其他輸入或沒有輸入：停止，`/data` 不改，回 1。

  `MANIFEST` 不複製進 `/data`。這一版之前做的備份沒有 `MANIFEST`，不能還原。每天排程的備份不需要人輸入。`OPERATIONS.md` 第 8 節的還原和演練指令跟著改成能輸入 `yes` 的寫法。

## 已知的缺口（不在這一輪修）

- B3：本機上的程式只要送對的 `Host`，仍然能呼叫管理功能。
- B6：email 出現在沒有固定格式的位置的行不會被刪；最後檢查會列出來，由操作人處理。
- B7：舊備份用原本的檔名留著、而較新的備份被刪掉時，還原只會印「距今 N 天」，操作人輸入 `yes` 就會還原出舊的。全部備份被刪掉時沒有辦法還原。

## 決策清單

| # | 決定 | 由誰 | 日期 |
|---|---|---|---|
| D1 | L1 採乙案：app 的兩句訊息（驗證碼不對、請等 N 秒）加上「或改用方式一的授權碼」，中英文各兩句；伺服器不動。丙案（改伺服器）不做 | 使用者 | 2026-12-18 |
| D2 | L2、L4、L5、L6 都放進這一輪，照原型的改法 | 使用者 | 2026-12-18 |
| D3 | L5 的檢查是 B3 的三項 | 使用者（D2，照原型） | 2026-12-18 |
| D4 | `README.md`「SSH 轉埠」那一句這一輪不動。本機開發、VPS 部署是正規操作，L5 不改變它們 | 使用者 | 2026-12-18 |
| D5 | 沒有訂閱的 email 索取驗證碼：畫面不說，app 的訊息改成條件句（丙案）。行為 8 不變 | 使用者 | 2026-12-18 |
| D6 | 沒有訂閱的 email 暫存在記憶體：政策第 2 段加一句，程式加定時清除（甲案） | 使用者 | 2026-12-18 |
| D7 | 政策第 8 段「不再需要時刪除」這一輪不改，等 TR182 | 使用者 | 2026-12-18 |
| D8 | 政策第 8 段備份那一句改成「訂閱紀錄和處理訂閱的紀錄檔每天會做一份加密的備份；資料刪除後，舊的備份裡可能還有副本。」，一句話就好 | 使用者 | 2026-12-18 |
| D9 | 第 9 段「訂閱紀錄的每日備份是加密的。」刪掉（助理對 D8「一句話就好」的理解，2026-12-18 已告知使用者） | 助理，待使用者驗收時確認 | 2026-12-18 |
| D10 | B1 第 1 句（條件句）的確切中英文、三句英文的寫法、第 4 列的標籤（實作時發現「寄到 {email}」和條件句矛盾，助理決斷改掉） | 助理起草，待使用者驗收時確認 | 2026-12-18 |
| D11 | L6：這一版之前的備份不相容；演練指令改成能輸入 `yes`；保留「昨天 03:15 前後」的提示（2026-12-18 已告知使用者） | 助理預設，待使用者驗收時確認 | 2026-12-18 |

## 依據

- 掃描報告：L1＝B-F9，L2＝B-F10（CWE-601），L4＝B-F12（CWE-625），L5＝B-F13（CWE-346），L6＝A-F4（CWE-345）。
- 原型實測（2026-12-18，暫存複本）：L2 自測 379→380 項全過；L5 自測 379→383 項全過，假的 `Host` 和帶 `Origin` 的 `POST` 由 200 變 403；L4 改前 Alice 被刪 5 行和 2 封信，改後 17/17 行都在，Git Bash 和 Linux 容器結果相同；L6 改名的舊備份由「還原成功」變成停止。
- D5 的依據：OWASP Authentication Cheat Sheet（條件句是正確範例，「已寄出」是錯誤範例）；OWASP ASVS 5.0.0 第 6.3.8 條；Firebase、Cognito、Clerk、Paddle Classic 的官方文件（2026-12-18 查）。
