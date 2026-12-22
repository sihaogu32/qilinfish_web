# 麒麟魚 Qilinfish — 工作室網頁

暗色系極簡程式工業風形象站。Spring Boot 4（Tomcat 11、Java 17）+ Thymeleaf MVVM 架構，前端走暗色 + 藏青單色強調，部署在 `qilinfish.com`（Contabo 的 VPS，經 Cloudflare Tunnel；見 `DEPLOY.md`）。

---

## 預覽
打開 `preview.html` 直接在瀏覽器看完整網站（中英所有頁面與彙整資訊），不必啟動伺服器。

`preview.html` 由 `tools/build_preview.py` 從真的網站產生，**不要手改**。網站或彙整資訊有改動時重新產生：

```bash
# 先在本機啟動網站（backend/ 下 java -jar target/qilinfish-website-*.jar，或 docker compose up）
python tools/build_preview.py                  # 預設抓 http://localhost:8080
python tools/build_preview.py --base http://localhost:18080
```

- CSS、JS、圖片、影片不複製，直接指向 repo 裡的檔案，所以 `preview.html` 要放在 repo 根目錄。
- 預覽裡表單不會送出；連結帶的 query string 頁面讀不到。
- 會轉址的網址不收進預覽（例如 `/products` 302 到 `/products/content`；已收掉的 `/products/verify`、`/survey/...` 302 到 `/products`）。連到會轉址的網址的連結，在預覽裡指向它最後到的那一頁，所以導覽列的「產品方案」點得開。

## 部署架構

```
content/
├── articles/<slug>/                                # 彙整資訊包（見下方「彙整資訊包」）
└── article-pairs.txt                               # 中英對應的彙整資訊的配對，由網站決定（見下方「對應的彙整資訊」）
license-server/                                     # 訂閱伺服器（Trunifact 的訂閱、授權碼、使用憑證）；容器和操作步驟見 `license-server/OPERATIONS.md`
backend/
├── pom.xml
├── src/main/java/com/qilinfish/website/
│   ├── QilinfishWebsiteApplication.java
│   ├── config/                                     # 中英文：/en/... 是英文，其餘是中文
│   │   ├── WebConfig.java                          # 每頁一組語系檔、語言由網址決定；彙整資訊包只公開 media/
│   │   ├── LangPathFilter.java                     # 拿掉 /en 再轉給同一個 Controller
│   │   ├── LangLocaleResolver.java
│   │   └── LangModelAdvice.java                    # 每頁都有的 lp（連結前綴）、htmlLang、zhUrl / enUrl
│   ├── controller/                                 # Controller 層
│   │   ├── HomeController.java                     # 沒有獨立首頁：/ 依切換鍵記住的語言或瀏覽器語言，導到 /about 或 /en/about
│   │   ├── AboutController.java
│   │   ├── ProductsController.java                 # /products 302 到 /products/content（英文到 /en/products/content，trunifact-only B1）、/products/content
│   │   ├── RetiredPagesController.java             # 已收掉的 /products/verify、/survey、/survey/verify、/survey/content：GET 302 到 /products（英文到 /en/products），POST 回 405（trunifact-only B2、B3）
│   │   ├── CasesController.java
│   │   ├── ContactController.java
│   │   ├── ResourcesController.java
│   │   └── BlogController.java                     # /blog、/blog/{slug}；清單從彙整資訊包產生；{slug} 是 8 碼代號
│   ├── model/                                      # 純資料 Model
│   │   ├── CaseModel.java
│   │   ├── ContactFormModel.java
│   │   ├── ResourceLinkModel.java
│   │   ├── ArticlePackageModel.java                # 彙整資訊包的 article.json；body 是拿掉提問框的 body.html
│   │   └── LandingDemoModel.java                   # 產品頁的一個可以點的示範（`landing/` 裡的一個檔）
│   ├── repository/
│   │   ├── ArticlePackageRepository.java           # 啟動時讀所有彙整資訊包並檢查，有錯就拒絕啟動
│   │   ├── ArticlePairRepository.java              # 讀 article-pairs.txt 並檢查
│   │   └── LandingDemoRepository.java              # 啟動時讀產品頁的 6 個示範檔；少了、不是 JSON、有不認得的欄位或沒有列，就拒絕啟動並寫出檔名
│   ├── service/MailService.java                    # 聯絡表單寄信
│   └── vb/                                         # ViewBinder（MVVM 的 VM）
│       ├── AboutViewBinder.java
│       ├── ProductsContentViewBinder.java
│       ├── CasesViewBinder.java
│       ├── ContactViewBinder.java
│       ├── ResourcesViewBinder.java
│       └── BlogViewBinder.java
└── src/main/resources/
    ├── application.yml                             # DB 連接埠保留 (3306)，autoconfig 已停用
    ├── landing/                                    # 產品頁三個示範的資料：<learning｜data｜brainstorm>-<zh｜en>.json，啟動時讀一次，少了或壞了就拒絕啟動
    ├── i18n/                                       # 每頁一組：<頁>.properties 中文、<頁>_en.properties 英文；新頁的 key 加頁面前綴（products_content 用 pc.）
    ├── static/css/qilinfish.css
    ├── static/js/qilinfish.js
    ├── static/media/                               # 頁面用的圖與短片（AI 生成的示意畫面）
    └── templates/
        ├── fragments/layout.html                   # navbar / footer / background fragment
        ├── fragments/head.html                     # 新頁的 <head>：title、description、og（D52）
        ├── fragments/blog.html                     # 部落格清單卡片的封面
        ├── fragments/landing.html                  # 產品頁三個示範共用的版面（點一列，右邊換成那一筆的原文）
        ├── blog.html                               # 部落格列表
        ├── blog/article.html                       # 所有彙整資訊共用的模板：網站外框 + 頁首 + body.html（不顯示提問框）
        ├── about.html
        ├── products_content.html                   # Trunifact 產品頁（landing page）/products/content：六段，前三段各有一個可以點的示範
        ├── cases.html
        ├── contact.html
        └── resources.html
```

## 彙整資訊包
網站讀的一篇彙整資訊，放在 `content/articles/<slug>/`（網站讀的資料夾是設定值 `qilinfish.articles.dir`，環境變數 `ARTICLES_DIR`，預設 `../content/articles`，從 `backend/` 啟動時就是這個 repo 的 `content/articles`）。
以前由 CompanyofOne 匯出；CompanyofOne 的 main 已經沒有這個匯出（CompanyofOne 的 buyer-standalone D13），新的彙整資訊怎麼產生彙整資訊包還沒決定（`docs/tracking.md` W2）。格式：

```
content/articles/<slug>/
├── article.json    # slug、lang（zh/en）、title、lede、summary、date（yyyy-MM-dd）、hero（image 必要、video 可省略）、cover
├── body.html       # 只有彙整資訊的內容（<article class="bl-post"> 裡面那一段），不能有 <html>／<head>／<style>
└── media/          # 素材；body.html 和 article.json 都寫 media/<檔名>
```

- 一篇彙整資訊只有一種語言：中文的只在 `/blog`，英文的只在 `/en/blog`；另一種語言的同一網址是 404。
- 網站外框（head、導覽列、頁尾、語言切換、CTA）、description、og、JSON-LD 都由網站依 `article.json` 產生，模板是 `blog/article.html`。
- 提問框：彙整資訊自己在參考資料前面寫一個提問框 `.bl-invite`（只有提問，沒有連結）。網站不顯示它，逐段閱讀和全貌閱讀都一樣（trunifact-only B6）；彙整資訊包的檔案不改。
  body.html 不會被重新輸出：讀包時用 jsoup 找到提問框在原檔的起訖位置，只拿掉那一段，其他內容和原檔逐字相同。
- CTA：有證據標記的彙整資訊，網站在最後加一行連到 `/products/content`，文字是 `i18n/blog*.properties` 的 `blog.sourced`。
- 頁首：有 `hero.video` 就播影片、`hero.image` 當載入前畫面；沒有影片就只顯示圖片。
- 只有 `media/` 對外公開，網址是 `/articles/<slug>/media/<檔名>`；`article.json`、`body.html` 不公開。
- 啟動檢查：slug 與資料夾同名、lang、必要欄位、引用的素材存在且在 `media/` 裡、`body.html` 不含 `<html>`／`<head>`／`<style>`、
  `.bl-invite` 剛好一個且框內沒有 `<a>`（CompanyofOne 以前匯出時也檢查這一條，main 已經拿掉，buyer-standalone D14）、`article.json` 沒有不認得的欄位。有錯就拒絕啟動，訊息列出每一篇、每一個錯。
- 樣式只用 `static/css/qilinfish.css`。這份和 CompanyofOne 的 `content/assets/css/qilinfish.css` 必須逐字相同，改一邊就要同步另一邊。
- 測試用的彙整資訊包在 `backend/src/test/resources/articles/`（配對是同層的 `article-pairs.txt`），不放 `content/`。

## 對應的彙整資訊
同主題、不同語言的兩篇彙整資訊由網站配成一對，記在彙整資訊包資料夾旁邊的 `article-pairs.txt`（即 `content/article-pairs.txt`），
一行一對，`#` 開頭是註解：

```
45eae31e = 51193b5b
```

- 有配對：彙整資訊頁的語言切換鍵互相指向對方，`<head>` 輸出兩語的 hreflang（完整網址）。
- 沒有配對：切換鍵到另一種語言的部落格清單，不輸出 hreflang。沒有這個檔案等於沒有配對。
- 啟動檢查：兩篇都要是彙整資訊包、一中一英、每篇最多出現在一對；有錯就拒絕啟動，訊息指出第幾行。
- 彙整資訊包和 CompanyofOne 都不知道配對；換掉彙整資訊包不會動到這個檔案。

## 撰寫規則
- **MVVM** — Model（純資料）/ ViewBinder（VM、view-only 欄位）/ Controller（綁 VB → 模板）/ View（Thymeleaf）
- **命名** — function 雙駝峰；所有 function 傳入變數加 `__` 前綴（如 `renderHome(Model __model)`）
- **暫不使用 DB** — `application.yml` 已關閉 `DataSourceAutoConfiguration` / `HibernateJpaAutoConfiguration`，但保留 `qilinfish.db.reserved-port: 3306` 與註解的 datasource block，未來啟用的步驟見 `DEPLOY.md` 的「加入 DB」

## 設計系統
- 配色：`--bg-0:#0a0a0c` 主底；`--accent: oklch(0.58 0.12 252)` 藏青單色強調
- 字型：Inter / Noto Sans TC（內文）+ JetBrains Mono（技術細節）
- 風格：細線條格線、十字準星、終端機 prompt、單色 status pill
- 互動：打字機（關於頁的開場標題與 WHAT 那句，各打一次）、滾動淡入 (IntersectionObserver)、聯絡表單前端驗證、中英切換（英文在 `/en/...`，切換時記在 cookie `qf_lang`；新頁面要中英文一起上線，彙整資訊可以只有一種語言）

## 部署
詳見 `DEPLOY.md` — Cloudflare Tunnel + Email Routing 的完整步驟。簡述：

```bash
cp .env.example .env       # 填 Gmail App Password、Cloudflare Tunnel Token
docker compose up -d --build
```

`content/` 唯讀掛進容器（`ARTICLES_DIR=/content/articles`）。上線彙整資訊：放進彙整資訊包（新的彙整資訊怎麼產生彙整資訊包還沒決定，`docs/tracking.md` W2）→ 提交 → 伺服器 `git pull` → `docker compose restart qilinfish-web cloudflared`（cloudflared 借用 web 的網路，要一起重啟），不用重建 image（見 `DEPLOY.md`「上線一篇彙整資訊」）。

## GitHub
Repo：<https://github.com/sihaogu32/qilinfish_web>

寄件流程：表單送出 → Spring Boot 透過 Gmail SMTP 寄到 `qilinfish@qilinfish.com` → Cloudflare Email Routing 自動轉發到 `qilinfish@gmail.com`。
（Cloudflare Email Routing 只支援接信轉發，不提供寄信 SMTP，所以寄送端仍走 Gmail。）

## 問卷資料
網站不再收問卷（trunifact-only，2026-12-17）：舊網址 302 到 `/products`，送出回 405。
以前收到的答案沒有刪，還在容器裡的 SQLite 檔 `/data/survey.db`（compose 的 `qilinfish-data` volume，重建容器不會不見）：
查核問卷在 `survey` 表，Trunifact 的問卷（改名前用舊名）在 `survey_content` 表，一份答案一列。網站已經不讀也不寫這個檔，volume 和掛載要留著（B4）。

在跑 `docker compose` 的那台機器上，把檔案複製出來：

```bash
docker cp qilinfish-web:/data/survey.db ./survey.db
```

再用免費的 [DB Browser for SQLite](https://sqlitebrowser.org/) 打開 `survey.db`，選 `survey` 或 `survey_content` 表，可以篩選，也可以「檔案 → 匯出 → 表格為 CSV」。
`survey.db` 有填寫者的名字和聯絡方式，不要放進 repo（`.gitignore` 已排除 `*.db`）。

## 後續
還沒做的事記在 `docs/tracking.md`。
