# 服務條款加上考試、認證和代寫的三條（terms-academic-claims）規格

- 狀態：已完成（2026-12-24 驗收，提交 96c7ea7）（2026-12-24 使用者核准，同日實作完）
- 票單：`design/features/terms-academic-claims/tickets.md`
- 前幾輪：`design/features/policy-peer-review/`（三頁政策補強，P6 和這一輪的 T5 有關）、`design/features/policy-ai-costs/`

## 目標

買家在服務條款讀得到三件事：

1. 不可以拿 Trunifact 做代寫、代筆或替別人作答。
2. 不可以對 Trunifact 做不實或誤導的陳述，包括對外說 Trunifact 保證通過考試。
3. 我們不保證通過考試或取得認證。

展示方式：本機啟動官網（設了 `LEGAL_NAME`），打開 `/terms` 和 `/en/terms`，在第 8 段和第 9 段看到下面的文字。

## 不在這一輪

退款政策、隱私權政策、官網和訂閱頁的文案、Trunifact 的程式、部署上線、條款修改的 email 通知、送 MoR 審核、律師審閱、Gumroad 禁售頁「在 Gumroad 以外履約的 AI 服務」那一項的查證。

## 行為

中文是準據版本（policy-peer-review P9）。英文是翻譯，意思要和中文相同。沒有列出的文字一律不動。

### 服務條款（`/terms`、`/en/terms`）

1. 第 8 段的清單，在「故意製作或散布假訊息；」之後、「轉售或分享你的訂閱。」之前新增兩項。第一項帶一個三小項的子清單。

   中文：

   1. `把 Trunifact 或它的產出用在學術不誠實的事，包括：`
      - `經營論文代寫、代筆服務，讓別人把成品當成自己的作品，交去評分或審查；`
      - `替別人完成作業、論文、考試或認證的作答；`
      - `把產出當成你自己獨立完成的作品，交給學校、考試或認證機構，而對方的規則不允許；`
   2. `對 Trunifact 做不實或誤導的陳述，包括但不限於宣稱或暗示使用 Trunifact 或它的產出就能保證通過考試，或取得認證、學位或成績；`

   英文：

   1. `use Trunifact or its output for academic dishonesty, including:`
      - `running an essay mill, paper mill or ghostwriting service whose customers submit the delivered work as their own for grading or review;`
      - `completing assignments, papers, exams or certification assessments for another person;`
      - `submitting output as work you did on your own to a school, an exam body or a certification body whose rules do not allow it;`
   2. `make false or misleading statements about Trunifact, including but not limited to claiming or suggesting that using Trunifact or its output guarantees passing an exam, or getting a certification, a degree or a grade;`

2. 第 8 段清單後面的兩個段落（嚴重違反時暫停或終止、我們停止提供時通知和退款）不改。新增的兩項違反時，適用同一句。
3. 第 9 段的清單，在「我們不保證 AI 產出的內容正確或完整（見第 7 段）。」之後、責任上限那一項之前新增一項：
   - 中文：`我們不保證你使用 Trunifact 或它的產出，就能通過考試，取得認證、學位或成績，或得到任何特定的結果。`
   - 英文：`We do not promise that using Trunifact or its output will make you pass an exam, get a certification, a degree or a grade, or get any specific result.`
4. 服務條款維持 12 段，段落 id 和順序不變。

### 日期

5. `application.yml` 的 `qilinfish.legal.updated` 改成 `2026-12-24`，三頁一起更新。驗收不在這一天時，改成驗收當天。

## 決策清單

| # | 決定 | 由誰 | 日期 |
|---|---|---|---|
| T1 | 三條都做：我們不保證通過（A）、不可以做代寫和代考（B）、不可以對外宣稱保證通過（C） | 使用者 | 2026-12-24 |
| T2 | B 用「交出去當自己的作品」來定義，論文代寫和代筆放在舉例裡。知情的客戶委託寫文章不在禁止範圍 | 使用者 | 2026-12-24 |
| T3 | C 的中文條文由使用者親自寫定：「對 Trunifact 做不實或誤導的陳述，包括但不限於宣稱或暗示使用 Trunifact 或它的產出就能保證通過考試，或取得認證、學位或成績；」。買家用自己的名義、自己負責的保證不在禁止範圍 | 使用者 | 2026-12-24 |
| T4 | A 列四項（考試、認證、學位、成績），加「任何特定的結果」 | 使用者 | 2026-12-24 |
| T5 | B 的第三小項留著。policy-peer-review 的 P6（不寫「不可以讓人以為全由真人撰寫」）維持不變：第三小項不要求買家標示 AI，只在對方有規則、而且規則不允許時才算違反 | 使用者 | 2026-12-24 |
| F1 | B、C 放在第 8 段「轉售或分享你的訂閱」之前；A 放在第 9 段「不保證 AI 產出正確或完整」之後 | 助理（實作細節） | 2026-12-24 |
| F2 | 英文翻譯由助理寫，驗收時一起看 | 助理（實作細節） | 2026-12-24 |
| F3 | 違反的後果用第 8 段現有的句子，不新增 | 助理（實作細節） | 2026-12-24 |
| F4 | `qilinfish.legal.updated` 改成驗收當天的日期；`LegalPagesTest` 加上新文字的檢查。測試類別上的 `qilinfish.legal.updated=2026-12-09` 是測試用的固定值，不改 | 助理（實作細節） | 2026-12-24 |
| F5 | B 的三個小項在 HTML 裡是第一項 `<li>` 裡面的 `<ul>` | 助理（實作細節） | 2026-12-24 |
| F6 | 英文維持兩處寫法：「讓別人把成品當成自己的作品」譯成「whose customers submit the delivered work as their own」；「就能通過考試」譯成「will make you pass an exam」 | 助理（使用者授權決斷疑慮），2026-12-24 驗收通過 | 2026-12-24 |
| F7 | `LegalPagesTest` 有一處斷言 `application.yml` 的日期，和行為 5 一起改成 2026-12-24 | 助理（實作細節） | 2026-12-24 |

## 依據

2026-12-24 讀了四組共 40 家產品和金流商的官方條款，讀到原文的 30 家。

- MoR 和金流：Paddle、Lemon Squeezy、FastSpring、Gumroad、Creem 點名 essay mill；Paddle 另外點名 ghostwriting 和「認證與考試準備服務」。它們管的是賣家賣什麼，沒有一家要求賣家把這一條寫進自己的使用者條款。
- B 的定義方式來自 FastSpring（「with intent that the purchaser will submit the delivered product as their own」）、Studocu 8.7 和 Anthropic 的使用政策。
- A 的句型來自 NASM、Coursera、edX 和 Elicit（「any specific results」）。
- C 在讀到原文的產品的使用者條款裡沒有先例。最接近的是 Consensus 的「false, misleading」陳述條文，和 Exam Edge 聯盟規則的「Do not make unsupported guarantees or claims.」。

## 已知天花板

1. 這些文字沒有經過律師審閱。
2. B 和 C 的違反，我們無法主動發現，只能在收到通報後處理。
3. 第 10 段寫了條款修改要在生效之前用 email 通知訂閱中的買家。這一輪只改文字，通知和上線是部署時的事。
4. 調查沒有讀到 QuillBot、Perplexity、SciSpace、2Checkout、PayPal 現行版和 Kaplan 主條款。Quizlet、Studocu、Brainly 讀的是公開存檔。
