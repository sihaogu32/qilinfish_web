# 三頁政策參考同類產品補強（policy-peer-review）規格

- 狀態：已完成（2026-12-17 驗收，提交 1acc1d6、935b3bd）（2026-12-16 使用者核准，同日實作完）
- 票單：`design/features/policy-peer-review/tickets.md`
- 追蹤：CompanyofOne `docs/tracking.md` TR179（服務商所在國家，不在這一輪）、TR164（自動刪除過期的個人資料，不在這一輪）
- 前幾輪：CompanyofOne 的 `design/features/paddle-live/`（三頁政策，PL6）、`design/features/policy-ai-costs/`（AI 費用）

## 目標

買家在三頁政策讀得到：訂閱結束後作品怎麼辦、我們終止時退不退錢、漲價提前多久通知、AI 產出由誰負責、資料保存多久、怎麼保護。

展示方式：本機啟動官網（設了 `LEGAL_NAME`），打開 `/terms`、`/refund`、`/privacy` 和英文的三頁，看到下面的文字。

## 不在這一輪

服務商所在國家（TR179）、自動刪除資料的程式（TR164）、年齡限制、地址、頁面版面、Trunifact 和訂閱伺服器的程式、部署到 VPS、送 Paddle 審核、律師審閱。

## 行為

中文是準據版本（P9）。英文是翻譯，意思要和中文相同。沒有列出的文字一律不動。

### 服務條款（`/terms`、`/en/terms`）

1. 第 4 段，價格那一項後面新增一項：
   - 中文：`Early Access 表示 Trunifact 還在持續開發，功能可能增加、調整或移除。這不影響你取消訂閱和申請退款的權利。`
   - 英文：`Early Access means that Trunifact is still being developed, and features may be added, changed or removed. This does not affect your right to cancel your subscription or ask for a refund.`
2. 第 4 段最後新增一項：
   - 中文：`訂閱結束後，Trunifact 最晚在一天後停止運作，之後就不能再使用，包括查看和匯出彙整資訊。你的彙整資訊和檔案仍然留在你的電腦上，我們不會刪除。請在訂閱結束之前，匯出你需要的彙整資訊。重新訂閱後，你可以繼續使用原來的內容。`
   - 英文：`After your subscription ends, Trunifact stops working within one day. You can then no longer use it, and this includes viewing and exporting compiled information. Your compiled information and files stay on your computer, and we do not delete them. Please export the compiled information you need before your subscription ends. If you subscribe again, you can continue with the same content.`
3. 第 7 段的清單變成下面 7 項，順序如下。

   中文：

   1. 你用 Trunifact 產出的彙整資訊和其他內容，在你和我們之間歸你所有。我們不主張這些內容的權利。（不改）
   2. 我們只提供框架，不提供任何形式的答案。你必須對產出負責任。
   3. AI 產出的內容可能有錯誤、遺漏或過時的資訊。Trunifact 的查核能幫你找出一部分問題，但不能保證找出全部。（不改）
   4. AI 產出的內容不是法律、醫療、財務或其他專業建議。需要專業判斷時，請找合格的專業人員。AI 也可能為別人產出相似的內容，所以我們不保證你的內容獨一無二。
   5. 發表或使用之前，請自己檢查內容。（刪掉後面的「你要為你發表和使用的內容負責。」，由第 2 項取代）
   6. 你放進 Trunifact 的資料（例如上傳的檔案），你要有權利使用。（不改）
   7. 你的彙整資訊和檔案存在你的電腦上。我們沒有副本，也不能幫你救回。請自己備份重要的內容。

   英文：

   1. （不改）
   2. We provide only a framework. We do not provide answers of any kind. You must take responsibility for the output.
   3. （不改）
   4. AI output is not legal, medical, financial or other professional advice. When you need professional judgment, ask a qualified professional. AI can also produce similar content for other people, so we do not promise that your content is unique.
   5. Check the content yourself before you publish or use it.
   6. （不改）
   7. Your compiled information and files are stored on your computer. We have no copy and cannot recover them for you. Please back up important content yourself.

4. 第 8 段的清單，在「轉售或分享你的訂閱」之前新增四項：

   中文：

   1. 對 Trunifact 做反向工程、反編譯或試圖取得原始碼，但法律允許的情況除外；
   2. 製作或散布惡意程式；
   3. 未經本人同意，用 AI 產生或使用他人的肖像或聲音，包括深偽內容；
   4. 故意製作或散布假訊息；

   英文：

   1. reverse engineer or decompile Trunifact or try to get its source code, except where the law allows it;
   2. make or spread malware;
   3. use AI to generate or use another person's likeness or voice without that person's consent, including deepfakes;
   4. deliberately make or spread disinformation;

5. 第 8 段最後新增一個段落：
   - 中文：`如果我們停止提供 Trunifact，或不是因為你違反條款而終止你的訂閱，我們會事先用 email 通知你，並退還這一期還沒使用的部分。`
   - 英文：`If we stop providing Trunifact, or end your subscription for a reason other than you breaking these terms, we will tell you by email in advance and refund the unused part of the current billing period.`
6. 第 10 段第 1 項拿掉「訂閱價格」，第 2 項後面新增一項寫價格：
   - 第 1 項中文：`我們要修改這份條款或退款政策時，會在生效之前用 email 通知訂閱中的買家，並在這裡更新日期。`
   - 第 1 項英文：`Before a change to these terms or the Refund Policy takes effect, we tell current subscribers by email and update the date on this page.`
   - 新增中文：`訂閱價格變更時，我們會在生效前至少 30 天用 email 通知你。新價格從生效後的下一次續訂開始適用。你不同意時，可以在那之前取消訂閱，之後就不會再扣款。`
   - 新增英文：`If the subscription price changes, we tell you by email at least 30 days before the change takes effect. The new price applies from your next renewal after that. If you do not agree, you can cancel before then, and you will not be charged again.`
7. 第 12 段最後新增一個段落：
   - 中文：`服務條款、退款政策和隱私權政策的中文版和英文版不一致時，以中文版為準。`
   - 英文：`If the Chinese and English versions of the Terms of Service, the Refund Policy or the Privacy Policy differ, the Chinese version applies.`
8. 服務條款維持 12 段，段落 id 和順序不變。

### 退款政策（`/refund`、`/en/refund`）

9. 第 2 段的例外清單最後新增一項：
   - 中文：`我們停止提供 Trunifact，或不是因為你違反條款而終止你的訂閱。這時我們會事先用 email 通知你，並退還這一期還沒使用的部分。`
   - 英文：`We stop providing Trunifact, or end your subscription for a reason other than you breaking the terms. Then we tell you by email in advance and refund the unused part of the current billing period.`
10. 退款政策維持 8 段，段落 id 和順序不變。

### 隱私權政策（`/privacy`、`/en/privacy`）

11. 第 6 段第 1 項，「Trunifact 用你自己的 API key…」那一句換掉，後面新增一句：
    - 中文：`Trunifact 用你自己的 API key，把你的 brief、提示、彙整資訊、你上傳的檔案的文字、AI 產生的圖片，以及研究和查核時讀到的網頁內容送給它們。請不要上傳你不想交給這些服務的資料。`
    - 英文：`Trunifact uses your own API key and sends them your briefs, prompts, compiled information, the text of the files you upload, the images the AI generates, and the web page content read during research and checking. Please do not upload material that you do not want to give to these services.`
12. 第 8 段的前三項換成下面五項。其餘三項（訂閱還有效時刪除、加密的備份、Paddle 的交易資料）不改。

    中文：

    1. 訂閱紀錄（包括 Paddle 的通知，以及我們寄給你的授權碼信和驗證碼信）：訂閱期間保存。訂閱結束後，在處理退款和爭議需要時繼續保存，不再需要時刪除。
    2. 沒有完成付款的結帳紀錄和伺服器紀錄檔：在找出錯誤和防止濫用需要時保存，不再需要時刪除。
    3. 聯絡表單和來信：在處理你的詢問需要時保存，不再需要時刪除。
    4. 問卷答案：在改進產品需要時保存，不再需要或你撤回同意時刪除。
    5. 你可以隨時寫信要求刪除，我們會在 30 天內處理。

    英文：

    1. Subscription records (including Paddle's notifications and the license code and verification code emails we send you): kept while the subscription lasts. After it ends, kept as long as we need them to handle refunds and disputes, and deleted when we no longer need them.
    2. Unfinished checkout records and server logs: kept as long as we need them to find errors and prevent abuse, and deleted when we no longer need them.
    3. Contact form messages and emails you send us: kept as long as we need them to handle your question, and deleted when we no longer need them.
    4. Survey answers: kept as long as we need them to improve the product, and deleted when we no longer need them or when you withdraw your consent.
    5. You can ask us by email to delete your data at any time. We handle your request within 30 days.

13. 第 8 段後面新增第 9 段，id `privacy-security`，是一個清單。

    中文標題：`9. 我們怎麼保護你的資料`

    1. 你的電腦和我們的網站、訂閱伺服器之間的連線是加密的。
    2. 訂閱紀錄的每日備份是加密的。
    3. 只有負責維護的人可以存取伺服器上的資料。
    4. 沒有任何傳輸或儲存方式是絕對安全的，所以我們不能保證資料絕對不會外洩。
    5. 如果發生個人資料外洩，我們會在查明後盡快用 email 通知受影響的人，並依法通報主管機關。

    英文標題：`9. How we protect your data`

    1. The connections between your computer and our website and subscription server are encrypted.
    2. The daily backups of the subscription records are encrypted.
    3. Only the people who maintain the servers can access the data on them.
    4. No method of transmission or storage is completely secure, so we cannot guarantee that data will never leak.
    5. If a personal data breach happens, we tell the people affected by email as soon as possible after we have established the facts, and we report it to the authorities as the law requires.

14. 原本的第 9 段（權利）變成第 10 段，原本的第 10 段（cookie、變更、生效日期）變成第 11 段。id 不變。第 2 段「cookie 和瀏覽器儲存，寫在第 10 段」改成第 11 段，英文相同。隱私權政策共 11 段。

### 日期

15. `application.yml` 的 `qilinfish.legal.updated` 改成 `2026-12-16`，三頁一起更新。

## 決策清單

| # | 決定 | 由誰 | 日期 |
|---|---|---|---|
| P1 | 停止提供，或不是因為買家違反條款而終止時，事先 email 通知並退還這一期未使用的部分 | 使用者 | 2026-12-16 |
| P2 | 寫明訂閱結束後不能用 Trunifact，檔案留在電腦上，請先匯出 | 使用者 | 2026-12-16 |
| P3 | 價格變更至少 30 天前 email 通知，從下一次續訂適用；其他條款的變更維持「生效之前」 | 使用者 | 2026-12-16 |
| P4 | AI 產出不是專業建議，不保證獨一無二；我們只提供框架，不提供任何形式的答案，使用者須對產出負責任 | 使用者 | 2026-12-16 |
| P5 | 寫明由買家自己備份 | 使用者 | 2026-12-16 |
| P6 | 禁止用途新增四項；不寫「不可以讓人以為全由真人撰寫」 | 使用者 | 2026-12-16 |
| P7 | 不寫年齡限制 | 使用者 | 2026-12-16 |
| P8 | 說明 Early Access 的意思 | 使用者 | 2026-12-16 |
| P9 | 中英文不一致時以中文版為準，只有這一個標準，不寫例外 | 使用者 | 2026-12-16 |
| P10 | 資料按種類寫保存標準，不寫天數，不再需要時刪除 | 使用者 | 2026-12-16 |
| P11 | 新增安全措施和外洩通知 | 使用者 | 2026-12-16 |
| P12 | 服務商所在國家這一輪不處理，列 TR179 | 使用者 | 2026-12-16 |
| P13 | 寫明買家上傳的檔案、圖片和讀到的網頁內容會送給 AI 服務 | 使用者 | 2026-12-16 |
| P14 | 維持不寫地址 | 使用者 | 2026-12-16 |
| P15 | 退款政策加上和 P1 相同的規則 | 使用者 | 2026-12-16 |
| F1 | P15 放在第 2 段的例外清單，避免和「超過 14 天不退」矛盾 | 助理（實作細節） | 2026-12-16 |
| F2 | 安全段放在保存期限後面，後兩段的編號順延，id 不變 | 助理（實作細節） | 2026-12-16 |
| F3 | 英文翻譯由助理寫，驗收時一起看 | 助理（實作細節） | 2026-12-16 |
| F4 | 更正 P13 的原文：「你上傳的檔案和圖片」改成「你上傳的檔案的文字、AI 產生的圖片」。上傳的圖片不會送給 AI；送出的圖是 AI 產生、送回去檢查的圖 | 助理（使用者授權決斷疑慮），2026-12-17 驗收通過 | 2026-12-16 |
| F5 | 更正 P5 的原文：拿掉「只」。部分內容會送給買家選的 AI 服務 | 助理（同上），2026-12-17 驗收通過 | 2026-12-16 |
| F6 | 更正 P2 的原文：寫明最晚一天後停止運作（金鑰有效 24 小時） | 助理（同上），2026-12-17 驗收通過 | 2026-12-16 |
| F7 | 更正 P10 的原文：訂閱紀錄補上 Paddle 的通知、授權碼信、驗證碼信 | 助理（同上），2026-12-17 驗收通過 | 2026-12-16 |

## 已知天花板

1. 這些文字沒有經過律師審閱。
2. P10 承諾「不再需要時刪除」，程式沒有自動刪除（TR164），要由使用者手動清理。
3. P1、P3 的通知和部分退款沒有自動化，發生時要由使用者寄信和在 Paddle 處理。終止通知和部分退款的步驟在 `license-server/OPERATIONS.md` 第 13 節（2026-12-17）；漲價通知（P3）還沒有步驟。
4. 每日備份要到部署時才啟用（CompanyofOne TR166）。隱私權政策寫了備份是加密的，開賣前要確認備份在跑、網站和訂閱伺服器都只走 https。
5. 匯出按鈕只有已驗收的主題有；其他主題的檔案仍然在買家的電腦上。
