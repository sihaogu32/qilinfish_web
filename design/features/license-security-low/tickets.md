# 訂閱伺服器資安修補，低度風險（license-security-low）票單

- 規格：`design/features/license-security-low/spec.md`
- 狀態：已完成（2026-12-19 驗收，提交 bda95ca、1a6455f、a25ac0e、50150a4、668cf37、6a7903a；LL1 在 `CompanyofOne` 的提交 44b391b）

| 票單 | 行為 | 相依 | 狀態 |
|---|---|---|---|
| LL1 | app 啟用頁的三句訊息（B1） | 無 | 已完成（2026-12-19 驗收，`CompanyofOne` 提交 44b391b） |
| LL2 | 語言切換連結（B2） | 無 | 已完成（2026-12-19 驗收，提交 bda95ca） |
| LL3 | 管理埠的檢查（B3） | LL2（同一個檔） | 已完成（2026-12-19 驗收，提交 1a6455f） |
| LL4 | 沒有訂閱的 email 定時清除（B4） | LL3（同一個檔） | 已完成（2026-12-19 驗收，提交 a25ac0e） |
| LL5 | 隱私權政策兩處（B5） | LL4 | 已完成（2026-12-19 驗收，提交 50150a4） |
| LL6 | 手冊第 11 節用固定文字比對（B6） | 無 | 已完成（2026-12-19 驗收，提交 668cf37） |
| LL7 | 備份的清單和還原前的確認（B7） | LL6（同一個檔） | 已完成（2026-12-19 驗收，提交 6a7903a） |

每張票單做完、測試全過時，存一份快照到 `.scratch/tickets/<票單>/`（改過的檔和測試輸出）。驗收前不提交。

## LL1　app 啟用頁的三句訊息

- 範圍：`CompanyofOne` 的 `app/`：`LicenseService.java` 的三句訊息、`ui/zh-en/license.txt` 的對照、相關測試。
- 驗收步驟：跑 app 的授權相關測試；用假的訂閱伺服器開啟用頁，中英文各看三種情況（寄出驗證碼、被限速、驗證碼錯）。
- 預期證據：測試全過；六張畫面上的句子和規格 B1 的表逐字相同。

## LL2　語言切換連結

- 範圍：`license-server/LicenseServer.java` 的 `langSwitch()`；`SelfTest.java` 加檢查。
- 驗收步驟：`powershell -File license-server\test.ps1 -Port <埠>`。
- 預期證據：自測全過；`/en//evil.example/x` 和 `/en/%5Cevil.example/x` 的連結都是 `/evil.example/x`；`/en/subscribe?x=1` 和 `/subscribe?x=1` 的連結和改前相同。

## LL3　管理埠的檢查

- 範圍：`LicenseServer.java` 的 `handleAdmin`；`SelfTest.java` 加檢查。
- 驗收步驟：自測；另外各送一個請求：正常的 `GET /admin/state`、`Host: attacker.example:<管理埠>`、帶 `Origin: https://attacker.example` 的 `POST /admin/ttl?seconds=86400`。
- 預期證據：自測全過；三個請求依序是 200、403、403，第三個之後 ttl 沒有變；`requests.log` 有兩行 `ADMIN-DENY`；`start.ps1` 啟動後的管理呼叫照常成功。

## LL4　沒有訂閱的 email 定時清除

- 範圍：`LicenseServer.java`（定時工作、清除的函式）；`SelfTest.java` 加檢查。
- 驗收步驟：自測。檢查要證明：沒有訂閱的 email 請求一次之後，不需要別的請求進來，過了期限它就不在記憶體裡（測試用縮短的期限或直接呼叫清除的函式）。
- 預期證據：自測全過；限速原本的檢查（[PL2]、[S1]）結果不變。

## LL5　隱私權政策兩處

- 範圍：`backend/src/main/resources/templates/legal/privacy_zh.html`、`privacy_en.html`、`LegalPagesTest.java`、`application.yml` 的 `qilinfish.legal.updated`。
- 驗收步驟：跑 `LegalPagesTest`；開中英文政策頁各截一張圖。
- 預期證據：測試全過；頁面上的句子和規格 B5 的表逐字相同；第 9 段剩四項。

## LL6　手冊第 11 節用固定文字比對

- 範圍：`license-server/OPERATIONS.md` 第 11 節。
- 驗收步驟：用真的伺服器產生的資料（Alice `alice@gmail.com`、攻擊者 `ali+ce@gmail.com`），照手冊走兩次：申請人是攻擊者、申請人是 Alice。Git Bash 和 Linux 容器各跑一次。
- 預期證據：第一次 Alice 的行數不變、攻擊者的全刪；第二次相反；兩個環境的結果逐檔相同。

## LL7　備份的清單和還原前的確認

- 範圍：`license-server/deploy/backup.sh`、`restore.sh`（含開頭的註解）、`OPERATIONS.md` 第 8 節。
- 驗收步驟：用假的貯體跑：備份、`restore latest` 輸入 `yes`、輸入 `no`、沒有標準輸入、改名的舊備份、沒有 `MANIFEST` 的備份；照手冊第 8 節的演練指令在 Docker 裡跑一次。
- 預期證據：依序是成功、成功、停止、停止、停止、停止，停止時 `/data` 沒有改、回 1；演練指令能跑完。
