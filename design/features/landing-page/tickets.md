# Trunifact landing page（landing-page）票單

- 規格：`design/features/landing-page/spec.md`（行為 B1–B16、決定 D1–D12、決斷 F1–F12、驗收 V1–V13）
- 狀態：已完成（2026-12-16 驗收，提交見各票單）
- 快照：每張做完就存一份到 CompanyofOne 的 `.scratch/tickets/<票單>/`（改過的檔案和證據 log）

| 票單 | 一個可觀察的行為 | 行為 | 驗收 | 相依 | 狀態 |
|---|---|---|---|---|---|
| LP1 | 產品頁是六段的 landing page，三個示範可以點 | B1–B11、B14–B16 | V1–V6、V8–V10、V13 | 無 | 已完成（2026-12-16 驗收，提交 f1ab30c；CompanyofOne 1c3c422） |
| LP2 | `/products` 和彙整資訊結尾用新的定位 | B12、B13 | V1、V7 | 無 | 已完成（2026-12-16 驗收，提交 2f2f550） |
| LP3 | 文件、術語和追蹤與新的頁面一致 | D9、F9 | 逐項核對 | LP1、LP2、LP4 | 已完成（2026-12-16 驗收，提交 990daa5；CompanyofOne 5a9b271） |
| LP4 | 頁面示範的就是產品真實的輸出 | B6、B7 | V2、V11、V12 | LP1 | 已完成（2026-12-16 驗收，提交 61cae60；CompanyofOne 449c03c） |

## LP1 產品頁是六段的 landing page，三個示範可以點

狀態：已完成（2026-12-16 驗收，提交 f1ab30c；CompanyofOne 1c3c422）

**範圍**

- `backend/src/main/resources/templates/products_content.html`、`fragments/landing.html`（新）、`fragments/layout.html`（版本字串，F5）。
- `backend/src/main/resources/landing/*.json`（新，6 個，F1）。
- `ProductsController.java`、`ProductsContentViewBinder.java`、`ArticlePackageRepository.java`、`ArticlePackageModel.java`（F1、F2）。
- `i18n/products_content.properties`、`products_content_en.properties`：換成新文案，刪沒有人用的鍵。
- `application.yml`、`backend/src/test/resources/application.properties`：刪 `qilinfish.demo`（F2）。
- `static/css/qilinfish.css`、`static/js/qilinfish.js`，和 CompanyofOne `content/assets/` 的兩份（F4）。
- 測試：產品頁的測試改成新行為；刪啟動檢查和實際案例的舊測試；其他測試裡的 `qilinfish.demo` 設定；`BlogControllerTest` 只改版本字串的斷言。

- 手機寬度的導覽列顯示 ZH／EN（F11，全站）。

**驗收步驟與預期證據**：V1–V6、V8–V10、V13。

**停止條件**：規格的停止條件；`findPassage`、`findEvidenceMarkedByLang` 或要刪的樣式還有別人在用（留著並回報）。

## LP2 `/products` 和彙整資訊結尾用新的定位

狀態：已完成（2026-12-16 驗收，提交 2f2f550）

**範圍**

- `i18n/products_index.properties`、`products_index_en.properties`：卡片標題、搜尋說明（B12）。
- `i18n/blog.properties`、`blog_en.properties`：彙整資訊結尾那一行（B13）。
- `ProductsIndexControllerTest`、`BlogControllerTest` 對應的斷言。

**驗收步驟與預期證據**：V1、V7。

**停止條件**：同一句還出現在範圍以外的頁面（列出來，由 Fable 決斷）。

## LP3 文件、術語和追蹤與新的頁面一致

狀態：已完成（2026-12-16 驗收，提交 990daa5；CompanyofOne 5a9b271）

**範圍**

- `CONTEXT.md`：定位句換成新主標；「證據標記」條目裡引用舊定位句的地方一起改（D9）。「限定條件」條目不動。
- `README.md`：產品頁的描述。
- `design/features/product-plans/spec.md`、`content-product/spec.md`、`article-evidence/spec.md`、`fact-limits/spec.md`：標頭各加一行「被取代」註記（F9）。
- CompanyofOne `docs/tracking.md`：只補充原有的 TR166（上線時要看的事）和 TR169，不新增項目。
- CompanyofOne 的 `data-zone`、`interface-language`、`learning-user-data` 三份規格：標頭各加一行 F7 的例外。

**驗收步驟與預期證據**

1. 每一處改動附改動前後的文字。
2. 兩個 repo 搜尋舊定位句、`qilinfish.demo`、「為什麼平常做不到」、「實際案例」的結果，逐筆說明是歷史敘述、已註記，還是漏改。

**停止條件**：要改已驗收規格的內文才說得通。

## LP4 頁面示範的就是產品真實的輸出

狀態：已完成（2026-12-16 驗收，提交 61cae60；CompanyofOne 449c03c）（2026-12-16 使用者指出：這些問題不處理，任務就沒有完成）

**範圍**

- CompanyofOne `app/`：學資料區的主題名稱跟想法的語言；檔案摘要和主題清單跟寫的當下的介面語言（F7）。中文的提示語逐字不變。附測試。
- `backend/src/main/resources/landing/data-zh.json`、`data-en.json` 和產品頁的測試：換成修好之後真實跑出來的內容（F8）。
- CompanyofOne `data/articles/23807ed9` 的 `article.html`、`outline.md`：CoreWeave 那一句改成使用者指定的句子（D7）。`data/` 不進版控。

**驗收步驟與預期證據**

1. V11：中英文各實跑 3 次的紀錄。英文的主題名稱、摘要、主題清單沒有中文。
2. V12：`landing/data-*.json` 的每一個字都和選用那一次的輸出相同。
3. V2：CompanyofOne `app` 全部測試。
4. 23807ed9 搜尋「超過 98%」是 0 筆。

**停止條件**：要改「找不到相關詞彙」的規則（learning-user-data D16，使用者的決定）才會過。
