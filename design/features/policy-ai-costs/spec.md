# 政策頁寫明 AI 費用由買家自己負擔（policy-ai-costs）規格

- 狀態：已完成（2026-12-15 驗收，提交 1a0999f、3d38a4f）
- 票單：`design/features/policy-ai-costs/tickets.md`
- 追蹤：CompanyofOne `docs/tracking.md` TR178（費用估計和費用統計，不在這一輪）
- 前幾輪：CompanyofOne 的 `design/features/paddle-live/`（三頁政策，PL6；它寫的「服務條款 12 段、退款政策 8 段」這一輪不變）、`design/features/openai-compatible/`（Parallel key，OC5、OC6）

## 目標

買家在服務條款和退款政策讀得到：AI 由買家自己準備，AI 的費用和我們無關，退款不包含 AI 的費用。

展示方式：本機啟動官網（設了 `LEGAL_NAME`），打開 `/terms`、`/en/terms`、`/refund`、`/en/refund`，看到下面的文字。

## 不在這一輪

費用估計和 Trunifact 的費用統計（TR178）、產品頁、隱私權政策的內容、提供者名稱、頁面版面、部署到 VPS、送 Paddle 審核。

## 行為

### 服務條款（`/terms`、`/en/terms`）

1. 第 6 段的標題改成下面的文字。段落 id `terms-ai-keys` 不變。
   - 中文：`6. AI 由你自己準備，費用和我們無關`
   - 英文：`6. You provide the AI; its costs have no connection with us`
2. 第 6 段是一個清單，共 7 句，順序如下。

   中文：

   1. Trunifact 不提供、不轉售、也不代購任何 AI 服務。訂閱費用只是 Trunifact 這個軟體的費用。
   2. Trunifact 需要的 AI 由你自己準備。你可以用雲端的 AI 服務，也可以用你自己架設的模型。
   3. 用你自己設定的相容服務時，上網搜尋和讀取網頁還需要你自己的 Parallel 帳號和 API key。Parallel 這一類你為了使用 Trunifact 而連接的第三方服務，是相關衍生服務，也由你自己準備。這一段對「AI 服務」和「AI 的費用」的規定，同樣適用於相關衍生服務和它們的費用。
   4. 不論用哪一種，AI 的全部費用都由你自己負擔。雲端服務的使用費由你直接付給那個服務；自己架設時，硬體、電費和其他成本由你自己承擔。這些費用不經過我們，我們不收取、不代收、也不抽成，和我們沒有關係。
   5. 你和 AI 服務之間的關係，適用那個服務自己的條款和隱私權政策，不適用這份條款。AI 服務的價格、額度、中斷、變更或停止，我們不能控制，也不負責。
   6. 退款政策退的是訂閱費用。你付給 AI 服務的費用，我們不能退還，請依那個服務自己的規則處理。
   7. 你的 API key 存在你的電腦上，Trunifact 只把它送給對應的 AI 服務，不會送給我們。（現有的句子，不改）

   英文：

   1. Trunifact does not provide or resell any AI service, and does not buy one for you. The subscription fee pays for the Trunifact software only.
   2. You provide the AI that Trunifact needs. You can use a cloud AI service or a model that you run yourself.
   3. If you use a compatible service you set up yourself, web search and page reading also need your own Parallel account and API key. Third-party services like Parallel that you connect to Trunifact are related services, and you provide them too. What this section says about an "AI service" and "AI costs" applies in the same way to related services and their costs.
   4. In both cases, you pay all the AI costs. You pay a cloud service's usage charges directly to that service. If you run a model yourself, you pay for the hardware, the electricity and any other costs. These costs do not pass through us. We do not charge them, collect them or take a share of them, and they have no connection with us.
   5. Your relationship with an AI service is covered by that service's own terms and privacy policy, not by these terms. We do not control an AI service's prices, quotas, outages, changes or shutdown, and we are not responsible for them.
   6. The Refund Policy refunds your subscription fee. We cannot refund what you paid to an AI service. For those charges, follow that service's own rules.
   7. Your API keys are stored on your computer. Trunifact sends each key only to its AI service, never to us.（現有的句子，不改）

3. 第 4 段的第一項（價格那一行）後面，在同一項裡接一句：
   - 中文：`這個價格只是 Trunifact 軟體的費用，不含 AI 的費用（見第 6 段）。`
   - 英文：`This price pays for the Trunifact software only. It does not include AI costs (see section 6).`
4. 服務條款維持 12 段，段落 id 和順序不變。其他段落的文字不動。

### 退款政策（`/refund`、`/en/refund`）

5. 第 4 段（id `refund-paddle`）的最後加一個段落：
   - 中文：`退款退的是你付給 Trunifact 的訂閱費用。你付給 AI 服務的費用不在退款範圍內，我們不能退還，請依那個服務自己的規則處理（見服務條款第 6 段）。`
   - 英文：`A refund gives back the subscription fee you paid for Trunifact. What you paid to an AI service is not part of the refund. We cannot refund it; for those charges, follow that service's own rules (see section 6 of the Terms of Service).`
6. 退款政策維持 8 段，段落 id 和順序不變。其他段落的文字不動。

### 日期

7. 三頁共用的最後更新日期改成 `2026-12-15`。隱私權政策的日期跟著變，它的內容不改。

## 介面（跨票單，名稱固定）

- 測試檔 `backend/src/test/java/com/qilinfish/website/controller/LegalPagesTest.java` 兩張票單都要加測試。規則：每張票單只**新增自己的一個測試方法**，放在 `everyPageLinksToTheThreePagesInItsOwnLanguage` 之前；不改既有的方法、常數和類別上的設定。
  - PA1 新增 `theTermsSayTheBuyerProvidesTheAiAndPaysForIt()`
  - PA2 新增 `theRefundPolicySaysAiCostsAreNotRefunded()`
- 測試類別上的 `qilinfish.legal.updated=2026-12-09` 是測試用的固定值，不改。

## 決策清單

| 編號 | 內容 | 由誰決定 | 日期 |
|---|---|---|---|
| D1 | 條款寫「訂閱不含 AI 費用」；不寫每月大約多少錢 | 使用者 | 2026-12-15 |
| D2 | 第 6 段的第 1、2、4、5、6 句照使用者貼的定稿 | 使用者 | 2026-12-15 |
| D3 | API key 存在哪的那一句留著，放最後一句，文字不改 | 使用者 | 2026-12-15 |
| D4 | 退款政策第 4 段最後加退款範圍的句子，維持 8 段 | 使用者 | 2026-12-15 |
| D5 | 服務條款第 4 段價格那一行後面補一句指到第 6 段 | 使用者 | 2026-12-15 |
| D6 | 第 6 段標題改成「AI 由你自己準備，費用和我們無關」，id 不改 | 使用者 | 2026-12-15 |
| D7 | 英文照對齊現有頁面用字後的那一版（行為 2、3、5 的英文） | 使用者 | 2026-12-15 |
| D8 | 個人開戶，提供者名稱不改 | 使用者 | 2026-12-15 |
| D9 | 費用估計和費用統計這一輪不做，列 TR178 | 使用者 | 2026-12-15 |
| D10 | 第 6 段第 2 句後面加第 3 句：Parallel 這一類買家連接的第三方服務是「相關衍生服務」，由買家自己準備；對 AI 服務和 AI 費用的規定同樣適用（寫法 B，用「衍生」） | 使用者 | 2026-12-15 |
| D11 | 第 4 段那一句和退款政策那一句不加「相關衍生服務」，靠「見第 6 段」指過去 | 使用者核准 | 2026-12-15 |
| D12 | 由 agent team（Opus）完成；有疑慮先問 Fable，Fable 不能決斷才問使用者；過程中確實確認現狀 | 使用者 | 2026-12-15 |

### Fable 採用的實作預設（不改變上面的決定；驗收報告會列出）

- F1　日期寫在 `backend/src/main/resources/application.yml` 的 `qilinfish.legal.updated`，值 `2026-12-15`。
- F2　測試方法的名稱和位置照「介面」一節。
- F3　句子裡提到另一頁的地方（第 6 段第 6 句的「退款政策」、退款政策新句子的「服務條款第 6 段」），照那一頁現有連到另一頁的寫法做成連結；連到條款第 6 段時用 `#terms-ai-keys`。同一頁裡的「見第 6 段」照現有的「見第 7 段」寫成純文字。
- F4　英文句子裡的引號寫成 HTML 裡的直引號字元。
- F5　句子的用字不可出現 `LegalPagesTest.FORBIDDEN` 清單裡的字（例如「金鑰」；條款寫「API key」）。

## 依據

- 16 個自備金鑰產品的條款、定價頁、說明頁原文（2026-12-15 讀）。最接近的四句：TypingMind 條款 §6.3、沉浸式翻譯的免責聲明、Novelcrafter 說明頁、Zed 條款 §7.1。
- Paddle 的 Domain Review 頁（2026-12-15 讀）：要求條款、退款政策、隱私權政策可從導覽到達，條款寫公司名稱或個人賣家的品牌；沒有要求揭露買家另外付給第三方的費用。
- 選「你自己設定的相容服務」時 Parallel key 必填，用途是搜尋和讀取網頁（CompanyofOne openai-compatible OC5、OC6；2026-12-15 讀規格和程式）。
- 第 6 段第 6 句和退款政策的新句子沒有前例，是自己寫的。

## 已知限度

1. 文字沒有經過律師看過。
2. 條款沒有寫 AI 的費用大約多少（D1、D9，TR178）。
