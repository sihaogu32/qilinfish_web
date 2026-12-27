// 訂閱伺服器的自測：扮演瀏覽器和 app，走完購買、三組請求和每一種失敗。
// 一般用 test.ps1 跑（它會開一個乾淨的資料夾、啟動、自測、重啟、再自測、停止）。
// 直接跑：java SelfTest.java --base http://127.0.0.1:18081 --data <伺服器資料夾> [--after-restart | --throttle <驗證碼請求的間隔秒數>]
//   （--after-restart、--throttle 接在前一次自測之後，讀資料夾裡的 selftest-memo.txt；伺服器由 test.ps1 照對應的參數重啟）
// Paddle 模式：java SelfTest.java --paddle --port 18081 --data <空的資料夾>（自己開假的 Paddle API、自己啟動和停止伺服器；用 port 和 port+1）
// 寄信：java SelfTest.java --mail --port 18081 --data <空的資料夾>（假的 Cloudflare Email Sending API 在 port+4；自己啟動和停止伺服器）
// 邊界：java SelfTest.java --limits --port 18081 --data <空的資料夾>（假付款模式、測試用的小上限；自己啟動和停止伺服器）
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECGenParameterSpec;
import java.security.spec.X509EncodedKeySpec;
import java.time.Instant;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class SelfTest {
    static String base = "http://127.0.0.1:18081", adminBase; // 管理請求走管理埠（主埠 + 2，paddle-live PL1）
    static Path data;
    static final HttpClient http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER).build();
    static int pass = 0, fail = 0, cookies = 0;
    static PublicKey serverPub;
    static final SecureRandom rnd = new SecureRandom();

    static HttpResponse<String> req(String method, String path, String body, String type) throws Exception {
        return raw((path.startsWith("/admin/") ? adminBase : base) + path, method, body, type);
    }
    /** 指定完整網址（例如故意把管理請求送到主埠）。 */
    static HttpResponse<String> raw(String url, String method, String body, String type) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(url));
        if (body == null) b.method(method, HttpRequest.BodyPublishers.noBody());
        else b.header("Content-Type", type).method(method, HttpRequest.BodyPublishers.ofString(body));
        HttpResponse<String> r = http.send(b.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (r.headers().firstValue("Set-Cookie").isPresent()) cookies++;
        return r;
    }
    /** 對不到訂閱的頁面（BF10）：規格的句子、回訂閱頁的連結，沒有不成立的承諾。 */
    static boolean noSubOk(String zh, String en) {
        return zh.contains("<p>網址不完整或不正確。如果你已經付款，授權碼會寄到付款時填的 email。</p>") && zh.contains("<a href='/subscribe'>回訂閱頁</a>") && !zh.contains("授權碼也")
            && en.contains("<p>The link is incomplete or incorrect. If you have paid, we send your license code to the email you used to pay.</p>") && en.contains("<a href='/en/subscribe'>Back to the subscription page</a>") && !en.contains("also sent");
    }
    static HttpResponse<String> get(String p) throws Exception { return req("GET", p, null, null); }
    static HttpResponse<String> post(String p, String json) throws Exception { return req("POST", p, json, "application/json"); }
    static HttpResponse<String> form(String p, String f) throws Exception { return req("POST", p, f, "application/x-www-form-urlencoded"); }
    static HttpResponse<String> key(String install) throws Exception { return post("/api/key", "{\"install\":\"" + install + "\"}"); }
    static HttpResponse<String> actCode(String code, String install) throws Exception { return post("/api/activate/code", "{\"code\":\"" + code + "\",\"install\":\"" + install + "\"}"); }
    static HttpResponse<String> start(String email) throws Exception { return post("/api/activate/email/start", "{\"email\":\"" + email + "\"}"); }
    static HttpResponse<String> finish(String email, String otp, String install) throws Exception { return post("/api/activate/email/finish", "{\"email\":\"" + email + "\",\"otp\":\"" + otp + "\",\"install\":\"" + install + "\"}"); }
    static void status(String sub, String st) throws Exception { req("POST", "/admin/status?sub=" + sub + "&status=" + st, null, null); }

    static String j(String body, String k) { Matcher m = Pattern.compile("\"" + k + "\"\\s*:\\s*\"([^\"]*)\"").matcher(body); return m.find() ? m.group(1) : null; }
    static void check(String name, boolean ok, String detail) { if (ok) pass++; else fail++; System.out.println((ok ? "PASS " : "FAIL ") + name + (detail.isEmpty() ? "" : " | " + detail)); }
    static String brief(HttpResponse<String> r) { return r.statusCode() + " " + r.body().substring(0, Math.min(90, r.body().length())).replace("\n", " "); }
    static void expect(String name, HttpResponse<String> r, int code, String contains) { check(name, r.statusCode() == code && r.body().contains(contains), brief(r)); }
    static void expectErr(String name, HttpResponse<String> r, int code, String err) { check(name, r.statusCode() == code && r.body().equals("{\"error\":\"" + err + "\"}"), brief(r)); }
    static String b64u(byte[] b) { return Base64.getUrlEncoder().withoutPadding().encodeToString(b); }
    static String install() { byte[] b = new byte[16]; rnd.nextBytes(b); return HexFormat.of().formatHex(b); }
    static String part(String jws, int i) { return new String(Base64.getUrlDecoder().decode(jws.split("\\.")[i]), StandardCharsets.UTF_8); }
    static long num(String payload, String k) { return Long.parseLong(payload.replaceAll(".*\"" + k + "\":(\\d+).*", "$1")); }
    static boolean verify(String jws, PublicKey pub) throws Exception {
        String[] p = jws.split("\\.");
        Signature v = Signature.getInstance("SHA512withECDSAinP1363Format");
        v.initVerify(pub);
        v.update((p[0] + "." + p[1]).getBytes(StandardCharsets.US_ASCII));
        try { return v.verify(Base64.getUrlDecoder().decode(p[2])); } catch (SignatureException e) { return false; }
    }
    static boolean keyOk(HttpResponse<String> r, String sub, String install) throws Exception {
        if (r.statusCode() != 200) return false;
        String jws = j(r.body(), "key");
        if (jws == null) return false;
        String pl = part(jws, 1);
        return verify(jws, serverPub) && pl.contains("\"sub\":\"" + sub + "\"") && pl.contains("\"install\":\"" + install + "\"");
    }
    // ---- paddle-live PL1：管理埠、頁尾 ----
    static final String[] ADMIN_PATHS = {"GET /admin/state", "GET /admin/outbox/latest?kind=code", "GET /admin/outbox/latest?kind=otp", "POST /admin/ttl?seconds=1",
        "POST /admin/status?sub=x&status=canceled", "POST /admin/paddle/cancel?sub=x&when=immediately", "POST /admin/paddle/sync", "GET /admin/paddle/precheck?email=a%40example.com",
        "GET /admin", "GET /admin/", "GET /ADMIN/state", "GET /%61dmin/state", "GET /admin%2Fstate", "GET /./admin/state", "GET /x/../admin/state", "GET /admin/./state", "GET /admin/nope"};
    /** 主埠對 /admin/ 開頭的每一條路徑回 404；管理埠回 200；管理埠只綁 127.0.0.1。 */
    static void adminLockdown(String tag) throws Exception {
        List<String> bad = new ArrayList<>();
        for (String mp : ADMIN_PATHS) {
            String[] x = mp.split(" ", 2);
            HttpResponse<String> r = raw(base + x[1], x[0], x[0].equals("POST") ? "" : null, "application/x-www-form-urlencoded");
            System.out.println("      主埠 " + mp + " -> " + r.statusCode());
            if (r.statusCode() != 404) bad.add(mp + " -> " + r.statusCode());
        }
        check(tag + "主埠對 /admin/ 開頭的每一條路徑回 404（" + ADMIN_PATHS.length + " 條，含大小寫、編碼、./、../ 的寫法）", bad.isEmpty(), String.join("；", bad));
        check(tag + "管理埠 GET /admin/state → 200", get("/admin/state").statusCode() == 200, adminBase);
        HttpResponse<String> s1 = raw(adminBase + "/subscribe", "GET", null, null), s2 = raw(adminBase + "/api/key", "POST", "{}", "application/json");
        check(tag + "管理埠只開 /admin/：/subscribe、/api/key → 404", s1.statusCode() == 404 && s2.statusCode() == 404, s1.statusCode() + " " + s2.statusCode());
        adminHostOrigin(tag);
        int ap = URI.create(adminBase).getPort(), tried = 0, refused = 0;
        StringBuilder who = new StringBuilder();
        for (var ni : Collections.list(java.net.NetworkInterface.getNetworkInterfaces())) {
            if (!ni.isUp() || ni.isLoopback()) continue;
            for (var addr : Collections.list(ni.getInetAddresses())) {
                if (!(addr instanceof java.net.Inet4Address)) continue;
                tried++;
                try (var so = new java.net.Socket()) { so.connect(new java.net.InetSocketAddress(addr, ap), 800); who.append(addr.getHostAddress()).append(" 連得上；"); }
                catch (java.io.IOException e) { refused++; who.append(addr.getHostAddress()).append(" 連不上；"); }
            }
        }
        // 沒有非本機位址可測（例如 --network none 的容器）：不算失敗也不算通過
        if (tried == 0) System.out.println("略過：沒有非本機位址可測（" + tag + "管理埠只綁 127.0.0.1：從這台電腦的非本機位址連不上）");
        else check(tag + "管理埠只綁 127.0.0.1：從這台電腦的非本機位址連不上", refused == tried, tried + " 個位址：" + who);
    }
    /** L5：用 socket 直接送一個管理請求（HttpClient 不准改 Host），回狀態碼。host 是 null 就不送 Host。 */
    static int adminRaw(String method, String path, String host, String... headers) throws Exception {
        try (var so = new java.net.Socket("127.0.0.1", URI.create(adminBase).getPort())) {
            so.setSoTimeout(5000);
            StringBuilder b = new StringBuilder(method + " " + path + " HTTP/1.1\r\n");
            if (host != null) b.append("Host: ").append(host).append("\r\n");
            for (String h : headers) b.append(h).append("\r\n");
            b.append("Content-Length: 0\r\nConnection: close\r\n\r\n");
            so.getOutputStream().write(b.toString().getBytes(StandardCharsets.US_ASCII));
            String line = new java.io.BufferedReader(new java.io.InputStreamReader(so.getInputStream(), StandardCharsets.US_ASCII)).readLine();
            return line == null ? -1 : Integer.parseInt(line.split(" ")[1]);
        }
    }
    /** L5：管理埠只收 Host 是 127.0.0.1／localhost 加管理埠、沒有 Origin、不是跨站的請求；被擋的 POST 不改狀態。 */
    static void adminHostOrigin(String tag) throws Exception {
        int ap = URI.create(adminBase).getPort();
        String[][] ok = {{"127.0.0.1:" + ap}, {"localhost:" + ap}, {"LOCALHOST:" + ap}, {"127.0.0.1:" + ap, "Sec-Fetch-Site: same-origin"}, {"127.0.0.1:" + ap, "Sec-Fetch-Site: none"}};
        String[][] no = {{"attacker.example:" + ap}, {"attacker.example"}, {"127.0.0.1"}, {"localhost"}, {"127.0.0.1:" + (ap - 2)}, {"127.0.0.1." + ":" + ap}, {"[::1]:" + ap}, {null},
            {"127.0.0.1:" + ap, "Origin: https://attacker.example"}, {"127.0.0.1:" + ap, "Origin: null"}, {"127.0.0.1:" + ap, "Origin: http://127.0.0.1:" + ap},
            {"127.0.0.1:" + ap, "Sec-Fetch-Site: cross-site"}, {"127.0.0.1:" + ap, "Sec-Fetch-Site: same-site"}};
        List<String> bad = new ArrayList<>();
        for (String[] c : ok) { int s = adminRaw("GET", "/admin/state", c[0], Arrays.copyOfRange(c, 1, c.length)); if (s != 200) bad.add(Arrays.toString(c) + " -> " + s + "（應該 200）"); }
        for (String[] c : no) { int s = adminRaw("GET", "/admin/state", c[0], Arrays.copyOfRange(c, 1, c.length)); if (s != 403) bad.add(Arrays.toString(c) + " -> " + s + "（應該 403）"); }
        check(tag + "[L5] 管理埠：Host 是 127.0.0.1／localhost 加管理埠、沒有 Origin、不是跨站 → 200；其他 " + no.length + " 種 → 403", bad.isEmpty(), String.join("；", bad));
        Pattern tp = Pattern.compile("\"ttl_seconds\":(\\d+)");
        Matcher m0 = tp.matcher(get("/admin/state").body());
        String before = m0.find() ? m0.group(1) : "?";
        int s1 = adminRaw("POST", "/admin/ttl?seconds=7", "127.0.0.1:" + ap, "Origin: https://attacker.example", "Content-Type: application/x-www-form-urlencoded");
        int s2 = adminRaw("POST", "/admin/ttl?seconds=7", "attacker.example:" + ap);
        Matcher m1 = tp.matcher(get("/admin/state").body());
        String after = m1.find() ? m1.group(1) : "?";
        check(tag + "[L5] 跨站表單（Origin）和換掉 Host 的 POST /admin/ttl → 403，有效期沒有被改", s1 == 403 && s2 == 403 && before.equals(after) && !before.equals("7"), s1 + " " + s2 + " " + before + "→" + after);
    }
    static boolean footerOk(String page, String site) {
        return page.contains("href='" + site + "/terms'>服務條款</a>") && page.contains("href='" + site + "/privacy'>隱私權政策</a>") && page.contains("href='" + site + "/refund'>退款政策</a>");
    }
    static String textOf(String html) { return html.replaceAll("<[^>]+>", ""); }

    // ---- subscription-english：英文頁（行為 1、2、10） ----
    /** 英文頁的頁尾連到官網的 /en/terms、/en/privacy、/en/refund。 */
    static boolean footerOkEn(String page, String site) {
        return page.contains("href='" + site + "/en/terms'>Terms of Service</a>") && page.contains("href='" + site + "/en/privacy'>Privacy Policy</a>") && page.contains("href='" + site + "/en/refund'>Refund Policy</a>");
    }
    static final Pattern SWITCH = Pattern.compile("<a id=lang-switch [^>]*?href='([^']*)'[^>]*>");
    static final Pattern CJK = Pattern.compile("[\\p{IsHan}\\u3000-\\u303F\\uFF00-\\uFFEF]");
    static final List<String> enLeaks = new ArrayList<>(), enHan = new ArrayList<>(), enSwitches = new ArrayList<>();
    static final Map<String, Integer> enExceptions = new TreeMap<>();
    static int enResponses = 0;
    static String enSite = "https://qilinfish.com";
    static HttpResponse<String> enGet(String p) throws Exception { HttpResponse<String> r = get(p); linkCheck("GET " + p, r); return r; }
    static HttpResponse<String> enForm(String p, String f) throws Exception { HttpResponse<String> r = form(p, f); linkCheck("POST " + p, r); return r; }
    /** 頁面上切換語言的連結：{href, 連結文字}；沒有回 null。 */
    static String[] switchOf(String page) {
        Matcher m = Pattern.compile("<a id=lang-switch href='([^']*)' [^>]*>([^<]*)</a>").matcher(page);
        return m.find() ? new String[]{m.group(1), m.group(2)} : null;
    }
    static boolean switchIs(String page, String href, String text) { String[] s = switchOf(page); return s != null && s[0].equals(href) && s[1].equals(text); }
    static String hideToken(String s) { return s.replaceAll("t=[A-Za-z0-9_-]{32,}", "t=<token>"); }
    /**
     * 連結檢查（行為 10）：英文頁的轉址 Location、站內的 href、表單 action、JS 的 location.href 要以 /en/ 開頭。
     * 例外只有：安裝檔下載（/download、/download/Trunifact-*.exe）、圖片（/download/help/*.png）、/api/、切換語言的連結（id=lang-switch）。
     * 連到官網的連結要是官網的 /en/ 版。英文頁的文字（切換語言的連結以外）不能有中文字。
     */
    static void linkCheck(String req, HttpResponse<String> r) {
        enResponses++;
        List<String[]> vals = new ArrayList<>();
        r.headers().firstValue("Location").ifPresent(v -> vals.add(new String[]{"Location", v}));
        if (r.headers().firstValue("Content-Type").orElse("").startsWith("text/html")) {
            String b = r.body();
            Matcher s = SWITCH.matcher(b);
            if (s.find()) { enSwitches.add(hideToken(req + " -> " + s.group(1))); b = b.substring(0, s.start()) + b.substring(s.end()).replaceFirst("[^<]*</a>", "</a>"); }
            else enLeaks.add(hideToken(req) + " 沒有切換語言的連結（行為 4）");
            Matcher m = Pattern.compile("(href|action)=(?:'([^']*)'|\"([^\"]*)\"|([^\\s'\">]+))").matcher(b);
            while (m.find()) vals.add(new String[]{m.group(1), m.group(2) != null ? m.group(2) : m.group(3) != null ? m.group(3) : m.group(4)});
            m = Pattern.compile("location\\.href='([^']*)'").matcher(b);
            while (m.find()) vals.add(new String[]{"location.href", m.group(1)});
            String visible = textOf(b.replaceAll("(?s)<style>.*?</style>", "")); // 含 <script> 裡的字（付款頁的狀態文字）
            Matcher h = CJK.matcher(visible);
            if (h.find()) enHan.add(hideToken(req) + " 「" + visible.substring(Math.max(0, h.start() - 10), Math.min(visible.length(), h.end() + 10)) + "」");
        }
        for (String[] kv : vals) {
            String v = kv[1].replace("&amp;", "&"), verdict = judge(v);
            if (verdict.startsWith("LEAK")) enLeaks.add(hideToken(req + "  " + kv[0] + "=" + v) + "  (" + verdict + ")");
            else if (verdict.startsWith("exception")) enExceptions.merge(verdict + " " + v.replaceAll("Trunifact[^/]*\\.exe", "Trunifact-*.exe").replace(base, "<public-url>"), 1, Integer::sum);
        }
    }
    static String judge(String v) {
        String p = v;
        if (p.startsWith(base + "/")) p = p.substring(base.length());
        else if (p.startsWith(enSite + "/")) return p.startsWith(enSite + "/en/") ? "ok-site" : "LEAK-site";
        else if (!p.startsWith("/") || p.startsWith("//")) return "external";
        if (p.startsWith("/en/")) return "ok";
        if (p.startsWith("/api/")) return "exception-api";
        if (p.matches("/download/help/[A-Za-z0-9-]+\\.png")) return "exception-image";
        if (p.equals("/download") || p.matches("/download/Trunifact[^/]*\\.exe")) return "exception-installer";
        return "LEAK";
    }
    /** 從 start 開始，跟著英文頁的 GET 連結和轉址走（只走 /en/ 底下，不跟到圖片和安裝檔）。回傳走過的路徑。 */
    static Set<String> crawl(String... start) throws Exception {
        Deque<String> qd = new ArrayDeque<>(List.of(start)); Set<String> seen = new LinkedHashSet<>();
        while (!qd.isEmpty() && seen.size() < 60) {
            String p = qd.poll(); if (!seen.add(p)) continue;
            HttpResponse<String> r = enGet(p);
            List<String> next = new ArrayList<>();
            r.headers().firstValue("Location").ifPresent(next::add);
            if (r.headers().firstValue("Content-Type").orElse("").startsWith("text/html")) {
                Matcher m = Pattern.compile("href='([^']*)'").matcher(SWITCH.matcher(r.body()).replaceAll(""));
                while (m.find()) next.add(m.group(1).replace("&amp;", "&"));
            }
            for (String n : next) { if (n.startsWith(base)) n = n.substring(base.length()); if (n.startsWith("/en/") && !n.matches(".*\\.(png|exe)$")) qd.add(n); }
        }
        return seen;
    }
    /** 連結檢查的結果：一個 check，並印出例外和切換連結。 */
    static void linkReport(String tag) {
        System.out.println("      連結檢查：英文頁的回應 " + enResponses + " 個；例外（照規則放行）：");
        enExceptions.forEach((k, v) -> System.out.println("        " + k + " ×" + v));
        for (String s : new LinkedHashSet<>(enSwitches)) System.out.println("        切換連結 " + s);
        check(tag + "連結檢查：英文頁的轉址、href、action、location.href 都在 /en/ 底下（例外：安裝檔、圖片、/api/、切換連結），官網連結是 /en/ 版",
            enResponses > 0 && enLeaks.isEmpty(), enResponses + " 個回應" + (enLeaks.isEmpty() ? "" : "，漏到中文的 " + enLeaks.size() + " 個：" + String.join("；", new LinkedHashSet<>(enLeaks))));
        check(tag + "英文頁的文字沒有中文字（切換語言的連結除外）", enHan.isEmpty(), String.join("；", new LinkedHashSet<>(enHan)));
        enLeaks.clear(); enHan.clear(); enSwitches.clear(); enExceptions.clear(); enResponses = 0;
    }

    static String otpFromMail() throws Exception { return get("/admin/outbox/latest?kind=otp").body().replaceAll("(?s).*Verification code: ([A-Z2-9]{4}-[A-Z2-9]{4}).*", "$1"); }
    static String sha(Path p) throws Exception { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(p))); }
    static long mails() throws Exception { try (var s = Files.list(data.resolve("outbox"))) { return s.count(); } }

    public static void main(String[] a) throws Exception {
        boolean after = false, paddle = false, mailMode = false, limits = false;
        int port = 0, throttleGap = 0;
        for (int i = 0; i < a.length; i++) switch (a[i]) {
            case "--throttle" -> throttleGap = Integer.parseInt(a[++i]);
            case "--mail" -> mailMode = true;
            case "--base" -> base = a[++i].replaceAll("/$", "");
            case "--data" -> data = Paths.get(a[++i]);
            case "--after-restart" -> after = true;
            case "--paddle" -> paddle = true;
            case "--limits" -> limits = true;
            case "--port" -> port = Integer.parseInt(a[++i]);
            default -> throw new IllegalArgumentException(a[i]);
        }
        if (data == null) throw new IllegalArgumentException("需要 --data <伺服器資料夾>");
        adminBase = "http://127.0.0.1:" + (URI.create(base).getPort() + 2);
        if (paddle) { PaddleTest.run(port, data); return; }
        if (mailMode) { MailTest.run(port, data); return; }
        if (limits) { LimitsTest.run(port, data); return; }
        Path pubFile = data.resolve("keys/server-public.b64"), privFile = data.resolve("keys/server-private.pk8"), memo = data.resolve("selftest-memo.txt");
        String pubText = Files.readString(pubFile, StandardCharsets.US_ASCII);
        serverPub = KeyFactory.getInstance("EC").generatePublic(new X509EncodedKeySpec(Base64.getDecoder().decode(pubText)));
        if (after) { afterRestart(pubFile, privFile, memo); return; }
        if (throttleGap > 0) { throttle(memo, throttleGap); return; }

        // ---- 金鑰對（行為 4） ----
        check("公鑰檔是一行 base64 的 X.509 SPKI，曲線 secp521r1", !pubText.contains("\n") && !pubText.contains("\r") && ((ECPublicKey) serverPub).getParams().toString().contains("secp521r1"), pubText.length() + " 字");
        check("私鑰檔在伺服器資料夾 keys/server-private.pk8", Files.isRegularFile(privFile), privFile.toString());
        keyFilePerms("新建的", privFile);

        // ---- 頁面和購買（行為 1–3） ----
        HttpResponse<String> root = get("/");
        check("GET / → 303 /subscribe", root.statusCode() == 303 && root.headers().firstValue("Location").orElse("").equals("/subscribe"), root.statusCode() + "");
        expect("訂閱頁有 Early Access 和選擇按鈕", get("/subscribe"), 200, "id=plan-early-access");
        expect("訂閱頁寫方案和價格 Early Access　US$5／月", get("/subscribe"), 200, "Early Access　US$5／月");
        expect("結帳頁有 email 欄位和假付款按鈕", get("/checkout?plan=early-access"), 200, "id=pay");
        expect("結帳頁寫方案和價格 Early Access　US$5／月", get("/checkout?plan=early-access"), 200, "方案：Early Access　US$5／月");
        expect("沒填 email 付款 → 400，說明原因", form("/pay", "plan=early-access"), 400, "請填一個有效的 email");
        expect("email 格式不對 → 400", form("/pay", "plan=early-access&email=abc"), 400, "請填一個有效的 email");
        expect("[PL1] 假付款模式沒有 GET /pay（default payment link 只在 Paddle 模式）→ 404", get("/pay?_ptxn=txn_01h2b0qpjc0xt8k5aw6nsdec4p"), 404, "找不到這一頁");

        String email0 = "first+" + System.currentTimeMillis() + "@example.com";
        HttpResponse<String> pay0 = form("/pay", "plan=early-access&email=" + URLEncoder.encode(email0, StandardCharsets.UTF_8));
        String thanks0 = get(pay0.headers().firstValue("Location").orElse("/x")).body();
        check("還沒有安裝檔時，付款完成頁說明還沒放上來", thanks0.contains("id=no-installer") && !thanks0.contains("id=download"), "");

        Path exe = data.resolve("downloads/Trunifact-0.0.0-selftest.exe");
        byte[] exeBytes = new byte[4096]; rnd.nextBytes(exeBytes);
        Files.write(exe, exeBytes);

        String email = "buyer+" + System.currentTimeMillis() + "@example.com";
        HttpResponse<String> pay = form("/pay", "plan=early-access&email=" + URLEncoder.encode(email, StandardCharsets.UTF_8));
        String loc = pay.headers().firstValue("Location").orElse("");
        String token = loc.replace("/thanks?t=", "");
        check("付款 → 303 /thanks?t=<32 字的 token>", pay.statusCode() == 303 && loc.startsWith("/thanks?t=") && token.length() == 32, pay.statusCode() + " token " + token.length() + " 字");
        HttpResponse<String> th = get(loc);
        String thanks = th.body();
        String code = thanks.replaceAll("(?s).*id=license-code>([A-Z0-9-]+)<.*", "$1");
        String sub = thanks.replaceAll("(?s).*訂閱編號 (sub_[a-z0-9]+)<.*", "$1");
        check("付款完成頁顯示 TRUN-XXXX-XXXX-XXXX 授權碼", th.statusCode() == 200 && code.matches("TRUN-[A-Z2-9]{4}-[A-Z2-9]{4}-[A-Z2-9]{4}"), code);
        check("[PL2] 付款完成頁的下載按鈕是固定的 <public-url>/download", thanks.contains("id=download href='" + base + "/download'"), "");
        check("[PL2] 付款完成頁說明瀏覽器的警告，連到說明頁 <public-url>/download/help", thanks.contains("id=unsigned-note") && thanks.contains("不常下載") && thanks.contains("id=help href='" + base + "/download/help'"), "");
        check("付款完成頁不用 cookie、不讓 token 經 Referer 外洩", th.headers().firstValue("Set-Cookie").isEmpty() && th.headers().firstValue("Referrer-Policy").orElse("").equals("no-referrer"), "");
        expect("錯的 token → 404", get("/thanks?t=" + b64u(new byte[24])), 404, "找不到這筆訂閱");
        expect("只知道訂閱編號 → 404", get("/thanks?sub=" + sub), 404, "找不到這筆訂閱");
        expect("空的 token → 404", get("/thanks?t="), 404, "找不到這筆訂閱");
        String mail = get("/admin/outbox/latest?kind=code").body();
        check("「寄出」的授權碼信寫成檔案：收件人、授權碼", mail.contains("To: " + email) && mail.contains(code), mail.split("\n")[0]);
        check("[PL2] 授權碼信有固定的下載連結、說明頁連結、Edge 和 Chrome 的文字步驟", mail.contains("Download the installer: " + base + "/download\n") && mail.contains("Help with screenshots: " + base + "/en/download/help")
            && mail.contains("Keep anyway") && mail.contains("Download suspicious file"), "");
        check("[SE4] 中文頁買的也收英文的授權碼信：subject「Your Trunifact license code」，內文沒有中文字，說明頁連到 /en/download/help", mail.contains("Subject: Your Trunifact license code\n")
            && mail.contains("License code: " + code) && !CJK.matcher(mail).find(), "");
        check("[PL2] 授權碼信和完成頁沒有「金鑰」「使用憑證」", !mail.contains("金鑰") && !mail.contains("使用憑證") && !thanks.contains("金鑰") && !thanks.contains("使用憑證"), "");

        // ---- 說明頁（PL2、F7） ----
        HttpResponse<String> help = get("/download/help");
        String hb = help.body();
        long imgs = Pattern.compile("<img src='/download/help/(edge-[1-5]|chrome-[1-3])\\.png'").matcher(hb).results().count();
        check("[IP14] 說明頁的 8 張截圖有寬高、alt 是空的（步驟文字已經說完圖的內容）", Pattern.compile("\\.png' alt='' loading=lazy width=[1-9]\\d* height=[1-9]\\d* ").matcher(hb).results().count() == 8, "");
        for (String p : List.of("/subscribe", "/en/subscribe", "/checkout", "/download/help", "/nope")) {
            String b = get(p).body();
            check("[IP14] " + p + " 有 <header>、<main>、<footer> 各一個", Pattern.compile("<header>|<main |<footer ").matcher(b).results().count() == 3
                && b.indexOf("<header>") < b.indexOf("</header><main class=card>") && b.contains("</main><footer class=foot id=legal>"), "");
        }
        check("[PL2] GET /download/help → 200，有 Edge 和 Chrome 兩段，8 張截圖", help.statusCode() == 200 && hb.contains("id=edge") && hb.contains("id=chrome") && imgs == 8, help.statusCode() + " " + imgs + " 張");
        check("[PL2] 說明頁沒有「金鑰」「使用憑證」，頁尾有三個連結", !hb.contains("金鑰") && !hb.contains("使用憑證") && footerOk(hb, "https://qilinfish.com"), "");
        Path assetsDir = Paths.get(System.getProperty("jdk.launcher.sourcefile", "SelfTest.java")).toAbsolutePath().getParent().resolve("assets");
        int same = 0;
        for (String n : List.of("edge-1", "edge-2", "edge-3", "edge-4", "edge-5", "chrome-1", "chrome-2", "chrome-3")) {
            HttpResponse<byte[]> im = http.send(HttpRequest.newBuilder(URI.create(base + "/download/help/" + n + ".png")).build(), HttpResponse.BodyHandlers.ofByteArray());
            if (im.statusCode() == 200 && im.headers().firstValue("Content-Type").orElse("").equals("image/png") && Arrays.equals(im.body(), Files.readAllBytes(assetsDir.resolve(n + ".png")))) same++;
        }
        check("[PL2] 8 張截圖都回 200 image/png，內容和 assets/ 的檔一樣", same == 8, same + " 張");
        expect("[PL2] 不在清單上的圖片名稱 → 404", get("/download/help/..%5Csubscriptions.tsv"), 404, "找不到這張圖");

        HttpResponse<byte[]> dl = http.send(HttpRequest.newBuilder(URI.create(base + "/download/Trunifact-0.0.0-selftest.exe")).build(), HttpResponse.BodyHandlers.ofByteArray());
        check("下載安裝檔 → 200，內容和伺服器上的檔一樣，是附件", dl.statusCode() == 200 && Arrays.equals(dl.body(), exeBytes) && dl.headers().firstValue("Content-Disposition").orElse("").contains("attachment"), dl.statusCode() + " " + dl.body().length + " bytes");
        expect("下載不存在的檔 → 404", get("/download/Trunifact-9.exe"), 404, "找不到安裝檔");
        expect("下載路徑跳出資料夾 → 404", get("/download/..%5Csubscriptions.tsv"), 404, "找不到安裝檔");

        // ---- 格式不對（介面：400 bad-request） ----
        String i1 = install(), i2 = install(), i3 = install();
        expectErr("/api/key 安裝識別碼 31 字 → 400 bad-request", key(i1.substring(1)), 400, "bad-request");
        expectErr("/api/key 安裝識別碼不是十六進位 → 400 bad-request", key("z" + i1.substring(1)), 400, "bad-request");
        expectErr("/api/key 不是 JSON → 400 bad-request", post("/api/key", "install=" + i1), 400, "bad-request");
        expectErr("/api/activate/code 沒有 code → 400 bad-request", post("/api/activate/code", "{\"install\":\"" + i1 + "\"}"), 400, "bad-request");
        expectErr("/api/activate/email/start 沒有 email → 400 bad-request", post("/api/activate/email/start", "{}"), 400, "bad-request");
        expectErr("/api/activate/email/finish 沒有 otp → 400 bad-request", post("/api/activate/email/finish", "{\"email\":\"" + email + "\",\"install\":\"" + i1 + "\"}"), 400, "bad-request");

        // ---- 授權碼啟用和換金鑰（行為 5、6） ----
        expectErr("還沒啟用就換金鑰 → 403 not-activated", key(i1), 403, "not-activated");
        expectErr("錯的授權碼 → 403 bad-code", actCode("TRUN-AAAA-AAAA-AAAA", i1), 403, "bad-code");
        HttpResponse<String> a1 = actCode(code, i1);
        check("用授權碼啟用 → 200，金鑰用伺服器公鑰驗得過，綁 (訂閱, 安裝識別碼)", keyOk(a1, sub, i1), brief(a1));
        String jws = j(a1.body(), "key"), header = part(jws, 0), payload = part(jws, 1);
        System.out.println("      標頭=" + header + " 內容=" + payload);
        check("標頭正好是 {\"alg\":\"ES512\"}", header.equals("{\"alg\":\"ES512\"}"), header);
        check("內容有 sub、install、plan=early-access、iat、exp", payload.matches("\\{\"sub\":\"sub_[a-z0-9]+\",\"install\":\"[0-9a-f]{32}\",\"plan\":\"early-access\",\"iat\":\\d+,\"exp\":\\d+\\}"), "");
        check("預設有效期 exp - iat = 86400（1 天）", num(payload, "exp") - num(payload, "iat") == 86400, (num(payload, "exp") - num(payload, "iat")) + "");
        check("簽章是 132 bytes（R‖S）", Base64.getUrlDecoder().decode(jws.split("\\.")[2]).length == 132, "");
        KeyPairGenerator g = KeyPairGenerator.getInstance("EC"); g.initialize(new ECGenParameterSpec("secp521r1"));
        check("別的 secp521r1 公鑰驗不過", !verify(jws, g.generateKeyPair().getPublic()), "");
        String[] pp = jws.split("\\.");
        check("改了內容（換成別的安裝識別碼）就驗不過", !verify(pp[0] + "." + b64u(payload.replace(i1, i2).getBytes(StandardCharsets.UTF_8)) + "." + pp[2], serverPub), "");
        check("/api/key → 200 新的金鑰", keyOk(key(i1), sub, i1), "");
        check("同一個安裝再用同一個授權碼啟用 → 200", keyOk(actCode(code, i1), sub, i1), "");

        expect("管理請求把有效期改成 5 秒", req("POST", "/admin/ttl?seconds=5", null, null), 200, "\"ttl_seconds\":5");
        String short5 = part(j(key(i1).body(), "key"), 1);
        check("改短後 exp - iat = 5", num(short5, "exp") - num(short5, "iat") == 5, "");
        expectErr("有效期不是數字 → 400", req("POST", "/admin/ttl?seconds=x", null, null), 400, "bad-request");
        req("POST", "/admin/ttl?seconds=86400", null, null);

        // ---- 訂閱狀態（行為 5） ----
        status(sub, "canceled");
        expectErr("canceled → /api/key 403 subscription-canceled", key(i1), 403, "subscription-canceled");
        expectErr("canceled → 用授權碼啟用 403 subscription-canceled", actCode(code, i1), 403, "subscription-canceled");
        start(email); String otpC = otpFromMail();
        expectErr("canceled → 用 email 驗證碼啟用 403 subscription-canceled", finish(email, otpC, i1), 403, "subscription-canceled");
        status(sub, "past_due");
        expectErr("past_due → /api/key 403 subscription-past_due", key(i1), 403, "subscription-past_due");
        expectErr("past_due → 用授權碼啟用 403 subscription-past_due", actCode(code, i1), 403, "subscription-past_due");
        start(email); String otpP = otpFromMail();
        expectErr("past_due → 用 email 驗證碼啟用 403 subscription-past_due", finish(email, otpP, i1), 403, "subscription-past_due");
        String i9 = install();
        expectErr("past_due 時用授權碼啟用另一份安裝 → 403 subscription-past_due", actCode(code, i9), 403, "subscription-past_due");
        status(sub, "active");
        check("改回 active → 200（被拒的啟用沒有取代原來的安裝）", keyOk(key(i1), sub, i1), "");
        expectErr("被拒的那份安裝沒有綁上 → not-activated", key(i9), 403, "not-activated");
        expectErr("管理請求狀態不對 → 400", req("POST", "/admin/status?sub=" + sub + "&status=paused", null, null), 400, "bad-request");

        // ---- email 驗證碼（行為 8）→ 新的啟用取代舊的（行為 7） ----
        long before = mails();
        expect("沒有訂閱的 email → 200 {\"ok\":true}", start("nobody@example.com"), 200, "{\"ok\":true}");
        check("沒有訂閱的 email 不寫信", mails() == before, "");
        expect("有訂閱的 email（大寫）→ 200 {\"ok\":true}", start(email.toUpperCase(Locale.ROOT)), 200, "{\"ok\":true}");
        check("「寄出」一封信", mails() == before + 1, "");
        String otp = otpFromMail();
        check("[S2] 信裡的驗證碼是 8 個英數字（XXXX-XXXX，字母表沒有 0、1、I、O）", otp.matches("[ABCDEFGHJKLMNPQRSTUVWXYZ23456789]{4}-[ABCDEFGHJKLMNPQRSTUVWXYZ23456789]{4}"), otp);
        String otpMail = get("/admin/outbox/latest?kind=otp").body();
        check("[SE4] 驗證碼信是英文：subject「Your Trunifact verification code」，有效時間和次數，內文沒有中文字", otpMail.contains("Subject: Your Trunifact verification code\n")
            && otpMail.contains("Verification code: " + otp + "\n\nThis code is valid for 10 minutes and works only once. After 5 incorrect attempts,") && !CJK.matcher(otpMail).find(), "");
        String wrong = otp.equals("AAAA-AAAA") ? "BBBB-BBBB" : "AAAA-AAAA";
        expectErr("錯的驗證碼 → 403 bad-otp", finish(email, wrong, i2), 403, "bad-otp");
        expectErr("沒有訂閱的 email 的驗證碼 → 403 bad-otp", finish("nobody@example.com", otp, i2), 403, "bad-otp");
        check("對的驗證碼 → 200 金鑰給第二份安裝", keyOk(finish(email, otp, i2), sub, i2), "");
        expectErr("同一個驗證碼用第二次 → 403 bad-otp", finish(email, otp, i2), 403, "bad-otp");
        expectErr("第一份安裝 → 403 install-replaced", key(i1), 403, "install-replaced");
        check("第二份安裝 → 200", keyOk(key(i2), sub, i2), "");
        start(email); String otp2 = otpFromMail(); String w2 = otp2.equals("AAAA-AAAA") ? "BBBB-BBBB" : "AAAA-AAAA";
        for (int i = 0; i < 5; i++) finish(email, w2, i3);
        expectErr("錯 5 次之後，對的驗證碼也 → 403 bad-otp", finish(email, otp2, i3), 403, "bad-otp");
        check("錯 5 次沒有影響已經啟用的第二份安裝", keyOk(key(i2), sub, i2), "");
        start(email); String otp3 = otpFromMail();
        check("重新取得驗證碼後可以用", keyOk(finish(email, otp3, i3), sub, i3), "第三份安裝");
        expectErr("第二份安裝 → 403 install-replaced", key(i2), 403, "install-replaced");

        // ---- 同一個授權碼重複用（行為 7） ----
        check("被取代的第二份安裝用授權碼（小寫）重新啟用 → 200", keyOk(actCode(code.toLowerCase(Locale.ROOT), i2), sub, i2), "");
        expectErr("第三份安裝 → 403 install-replaced", key(i3), 403, "install-replaced");
        HttpResponse<String> st = get("/admin/state");
        check("/admin/state 列出訂閱、授權碼、目前安裝、被取代的安裝", st.body().contains(code) && st.body().contains("\"install\":\"" + i2 + "\"") && st.body().contains(i1) && st.body().contains(i3), "");
        String codeMail = get("/admin/outbox/latest?kind=code").body();
        check("/admin/outbox/latest?kind=code 拿到最新的授權碼信", codeMail.contains(code), "");
        expectErr("/admin/outbox/latest 種類不對 → 400", get("/admin/outbox/latest?kind=x"), 400, "bad-request");
        expectErr("不存在的 /api 請求 → 404", post("/api/nope", "{}"), 404, "not-found");

        // ---- 量測 ----
        long[] rt = new long[50];
        for (int i = 0; i < 50; i++) { long t0 = System.nanoTime(); key(i2); rt[i] = (System.nanoTime() - t0) / 1000; }
        Arrays.sort(rt);
        System.out.println("MEASURE 金鑰長度 " + jws.length() + " 字；公鑰檔 " + pubText.length() + " 字");
        System.out.println("MEASURE /api/key 來回 x50（微秒）：最小 " + rt[0] + "、中位數 " + rt[25] + "、最大 " + rt[49]);

        // ---- paddle-live PL1：管理埠、頁尾的三個連結、對外網址 ----
        adminLockdown("[PL1] ");
        String site = "https://qilinfish.com";
        check("[PL1] 訂閱頁、結帳頁、付款完成頁、找不到的頁的頁尾都有服務條款、隱私權政策、退款政策（預設 --site-url）",
            footerOk(get("/subscribe").body(), site) && footerOk(get("/checkout").body(), site) && footerOk(get(loc).body(), site) && footerOk(get("/nope").body(), site), site);
        check("[PL1] 授權碼信的連結用 --public-url（預設 http://127.0.0.1:<主埠>）", mail.contains(base + "/download\n") && mail.contains(base + "/en/download/help"), base);

        // ---- 更新付款方式的路徑（paddle-checkout 介面）：假付款模式轉到訂閱頁 ----
        HttpResponse<String> bill = get("/billing");
        check("假付款模式 GET /billing → 302 /subscribe", bill.statusCode() == 302 && bill.headers().firstValue("Location").orElse("").equals("/subscribe"), bill.statusCode() + " " + bill.headers().firstValue("Location").orElse(""));

        englishFake(assetsDir, site);
        aboutBlock(site);

        check("全部回應都沒有 Set-Cookie", cookies == 0, cookies + " 個");
        Files.writeString(memo, String.join("\n", i2, i3, sub, code, sha(pubFile), sha(privFile)));
        if (posixFs(privFile)) { // 模擬部署線看到的 644：重啟時伺服器要補設成 600
            Files.setPosixFilePermissions(privFile, java.nio.file.attribute.PosixFilePermissions.fromString("rw-r--r--"));
            System.out.println("      已把私鑰檔改成 644，重啟後檢查");
        }
        System.out.println("RESULT pass=" + pass + " fail=" + fail + " sub=" + sub + " code=" + code);
        System.exit(fail == 0 ? 0 : 1);
    }

    /** subscription-english SE1：假付款模式的英文頁（/en/ 前綴）。每一個英文回應都經過連結檢查。這時 downloads/ 已經有安裝檔。 */
    static void englishFake(Path assetsDir, String site) throws Exception {
        String T = "[SE1] ";
        for (String p : List.of("/en/", "/en")) {
            HttpResponse<String> r = enGet(p);
            check(T + "GET " + p + " → 303 /en/subscribe", r.statusCode() == 303 && r.headers().firstValue("Location").orElse("").equals("/en/subscribe"), r.statusCode() + " " + r.headers().firstValue("Location").orElse(""));
        }
        String sp = enGet("/en/subscribe").body();
        check(T + "/en/subscribe：<html lang=en>，英文的方案和價格，按鈕連到 /en/checkout", sp.startsWith("<!doctype html><html lang=en>") && sp.contains("Trunifact Early Access · US$5 per month")
            && sp.contains("id=plan-early-access href='/en/checkout?plan=early-access'>Choose Early Access</a>"), "");
        check(T + "英文頁的頁尾連到官網的 /en/terms、/en/privacy、/en/refund", footerOkEn(sp, site), "");
        check(T + "不帶 /en 的訂閱頁還是中文（D2）", get("/subscribe").body().startsWith("<!doctype html><html lang=zh-Hant>"), "");
        String co = enGet("/en/checkout?plan=early-access").body();
        check(T + "/en/checkout：英文的 email 表單，送到 /en/pay", co.contains("<form method=post action=/en/pay>") && co.contains("Email (we send your license code here)") && co.contains("id=pay>Complete payment (fake)<"), "");
        expect(T + "POST /en/pay email 格式不對 → 400，英文的錯誤訊息", enForm("/en/pay", "plan=early-access&email=abc"), 400, "id=error>Enter a valid email address, for example name@example.com.<");
        String email = "en-buyer+" + System.currentTimeMillis() + "@example.com";
        HttpResponse<String> pay = enForm("/en/pay", "plan=early-access&email=" + URLEncoder.encode(email, StandardCharsets.UTF_8));
        String loc = pay.headers().firstValue("Location").orElse("");
        check(T + "POST /en/pay → 303 /en/thanks?t=<token>", pay.statusCode() == 303 && loc.matches("/en/thanks\\?t=[A-Za-z0-9_-]{32}"), pay.statusCode() + "");
        String th = enGet(loc).body();
        check(T + "/en/thanks：授權碼、下載 <public-url>/download、說明頁 <public-url>/en/download/help", th.contains("<h1 class=ok>Payment complete</h1>") && th.matches("(?s).*id=license-code>TRUN-[A-Z2-9]{4}-[A-Z2-9]{4}-[A-Z2-9]{4}<.*")
            && th.contains("id=download href='" + base + "/download'>Download the Trunifact installer<") && th.contains("id=help href='" + base + "/en/download/help'"), "");
        expect(T + "/en/thanks 錯的 token → 404 英文", enGet("/en/thanks?t=" + b64u(new byte[24])), 404, "<h1 class=bad>Subscription not found</h1>");
        check("[BF10] 對不到訂閱（假付款模式）：規格的句子和回訂閱頁的連結（中、英）", noSubOk(get("/thanks?t=nope").body(), enGet("/en/thanks?t=nope").body()), "");
        String enMail = get("/admin/outbox/latest?kind=code").body();
        check("[SE4] 英文頁買的授權碼信：英文，下載 <public-url>/download，說明頁 <public-url>/en/download/help", enMail.contains("To: " + email + "\nSubject: Your Trunifact license code\n")
            && enMail.contains("Download the installer: " + base + "/download\n") && enMail.contains("Help with screenshots: " + base + "/en/download/help\n") && !CJK.matcher(enMail).find(), enMail.split("\n")[0]);
        List<String> badRows = new ArrayList<>();
        for (String l : Files.readAllLines(data.resolve("subscriptions.tsv"), StandardCharsets.UTF_8)) if (!l.isBlank() && l.split("\t", -1).length != 16) badRows.add(l.split("\t")[0] + "=" + l.split("\t", -1).length);
        check("[SE4] subscriptions.tsv 每一列還是 16 欄（不存語言，D8）", badRows.isEmpty(), String.join(",", badRows));
        HttpResponse<String> dl = enGet("/en/download");
        check(T + "/en/download → 302 到安裝檔（例外：安裝檔不在 /en/ 底下）", dl.statusCode() == 302 && dl.headers().firstValue("Location").orElse("").startsWith("/download/Trunifact"), dl.statusCode() + "");
        expect(T + "/en/download/<不存在的檔> → 404 英文", enGet("/en/download/Trunifact-9.exe"), 404, "<h1 class=bad>Installer not found</h1>");
        // 英文說明頁：8 個英文步驟；圖片用 assets/ 裡的 en-*.png，有幾張就顯示幾張，不顯示中文的截圖
        String hb = enGet("/en/download/help").body();
        List<String> enImgs = new ArrayList<>();
        for (String n : List.of("en-edge-1", "en-edge-2", "en-edge-3", "en-edge-4", "en-edge-5", "en-chrome-1", "en-chrome-2", "en-chrome-3")) if (Files.isRegularFile(assetsDir.resolve(n + ".png"))) enImgs.add(n);
        long shown = Pattern.compile("<img src='/download/help/en-(edge-[1-5]|chrome-[1-3])\\.png'").matcher(hb).results().count();
        long steps = Pattern.compile("<li>").matcher(hb).results().count();
        check(T + "/en/download/help：英文，Edge 和 Chrome 共 8 步，英文截圖 " + enImgs.size() + " 張都顯示，沒有中文的截圖", hb.contains("<h1>Browser warnings when you download the installer</h1>") && steps == 8
            && shown == enImgs.size() && !hb.contains("src='/download/help/edge-") && !hb.contains("src='/download/help/chrome-"), steps + " 步，" + shown + " 張");
        int same = 0;
        for (String n : enImgs) {
            HttpResponse<byte[]> im = http.send(HttpRequest.newBuilder(URI.create(base + "/download/help/" + n + ".png")).build(), HttpResponse.BodyHandlers.ofByteArray());
            if (im.statusCode() == 200 && Arrays.equals(im.body(), Files.readAllBytes(assetsDir.resolve(n + ".png")))) same++;
        }
        check(T + "英文截圖都回 200，內容和 assets/ 的檔一樣", same == enImgs.size(), same + "/" + enImgs.size());
        check("[SE5] 英文說明頁：Edge 第 5 步寫畫面上的 \"Open file\"；中文說明頁還是 8 張中文截圖", hb.contains("Select &quot;Open file&quot; under the file name to run the installer.")
            && Pattern.compile("<img src='/download/help/(edge-[1-5]|chrome-[1-3])\\.png'").matcher(get("/download/help").body()).results().count() == 8, "英文截圖 " + enImgs);
        HttpResponse<String> img404 = enGet("/en/download/help/edge-9.png");
        check(T + "/en/download/help/<不在清單上的圖> → 404 英文，連回 /en/download/help", img404.statusCode() == 404 && img404.body().contains("<h1 class=bad>Image not found</h1>") && img404.body().contains("href='/en/download/help'"), img404.statusCode() + "");
        HttpResponse<String> nf = enGet("/en/nope");
        check(T + "/en/<不存在的頁> → 404 英文，連回 /en/subscribe", nf.statusCode() == 404 && nf.body().contains("<h1 class=bad>Page not found</h1>") && nf.body().contains("href='/en/subscribe'"), nf.statusCode() + "");
        expect(T + "假付款模式 GET /en/pay → 404 英文", enGet("/en/pay?_ptxn=txn_01h2b0qpjc0xt8k5aw6nsdec4p"), 404, "Page not found");
        HttpResponse<String> bill = enGet("/en/billing");
        check(T + "假付款模式 GET /en/billing → 302 /en/subscribe", bill.statusCode() == 302 && bill.headers().firstValue("Location").orElse("").equals("/en/subscribe"), bill.statusCode() + "");
        HttpResponse<String> st = enForm("/en/start", "email=a%40example.com");
        check(T + "假付款模式 POST /en/start → 303 /en/checkout", st.statusCode() == 303 && st.headers().firstValue("Location").orElse("").equals("/en/checkout"), st.statusCode() + "");
        expectErr(T + "啟用用的 JSON API 只在原來的路徑：POST /en/api/key → 404 not-found", post("/en/api/key", "{\"install\":\"" + install() + "\"}"), 404, "not-found");

        // ---- SE3：切換語言的連結（行為 4、D9） ----
        String S = "[SE3] ";
        String zhSub = get("/subscribe").body();
        check(S + "中文頁的切換連結顯示 English，連到同一頁的英文版；放在頁首區塊外面", switchIs(zhSub, "/en/subscribe", "English") && zhSub.contains("<div class=top id=top>Trunifact 訂閱（測試用的本機伺服器，不會真的收費）</div><div id=lang "), String.valueOf(Arrays.toString(switchOf(zhSub))));
        check(S + "英文頁的切換連結顯示 中文，連到同一頁的中文版", switchIs(sp, "/subscribe", "中文"), Arrays.toString(switchOf(sp)));
        check(S + "保留查詢字串：/checkout?plan=early-access ↔ /en/checkout?plan=early-access", switchIs(get("/checkout?plan=early-access").body(), "/en/checkout?plan=early-access", "English") && switchIs(co, "/checkout?plan=early-access", "中文"), "");
        check(S + "保留多個參數的查詢字串（& 寫成 &amp;）", switchIs(enGet("/en/nope?a=1&b=2").body(), "/nope?a=1&amp;b=2", "中文") && switchIs(get("/nope?a=1&b=2").body(), "/en/nope?a=1&amp;b=2", "English"), "");
        check(S + "完成頁的切換連結保留 token", switchIs(th, loc.replace("/en/thanks", "/thanks"), "中文") && switchIs(get(loc.replace("/en/thanks", "/thanks")).body(), loc, "English"), "");
        check(S + "表單送出才到的頁（POST /pay 填錯）連到另一個語言的填 email 頁", switchIs(enForm("/en/pay", "plan=early-access&email=abc").body(), "/checkout", "中文") && switchIs(form("/pay", "plan=early-access&email=abc").body(), "/en/checkout", "English"), "");
        check(S + "說明頁、404 頁也有切換連結", switchIs(hb, "/download/help", "中文") && switchIs(get("/download/help").body(), "/en/download/help", "English") && switchIs(get("/nope").body(), "/en/nope", "English"), "");
        { String a = enGet("/en//evil.example/x").body(), b = enGet("/en/%5Cevil.example/x").body(), c = enGet("/en/%5C/%2F%5Cevil.example/x").body();
          check(S + "L2：切換連結只連到本站：/en//evil.example/x、/en/%5Cevil.example/x 的 中文 連到 /evil.example/x（開頭只有一個 /）", switchIs(a, "/evil.example/x", "中文") && switchIs(b, "/evil.example/x", "中文") && switchIs(c, "/evil.example/x", "中文"), Arrays.toString(switchOf(a)) + Arrays.toString(switchOf(b)) + Arrays.toString(switchOf(c))); }
        { String[] ps = {"/en/%09/evil.example/x", "/en/%0A/evil.example/x", "/en/%0D/evil.example/x", "/en/%09%5Cevil.example/x", "/en/%2F%0D%0A%09/evil.example/x"};
          List<String> bad = new ArrayList<>();
          for (String p : ps) { String pg = enGet(p).body(); if (!switchIs(pg, "/evil.example/x", "中文")) bad.add(p + " -> " + Arrays.toString(switchOf(pg)).replace("\t", "<TAB>").replace("\n", "<LF>").replace("\r", "<CR>")); }
          check(S + "L2：開頭夾著 tab、換行（%09、%0A、%0D）的路徑，中文 也連到 /evil.example/x（瀏覽器會刪掉 tab、換行，不能剩下 //）", bad.isEmpty(), String.join("；", bad)); }
        check(S + "L2：正常頁的切換連結不變：/en/subscribe?x=1 → /subscribe?x=1；/subscribe?x=1 → /en/subscribe?x=1", switchIs(enGet("/en/subscribe?x=1").body(), "/subscribe?x=1", "中文") && switchIs(get("/subscribe?x=1").body(), "/en/subscribe?x=1", "English"), "");

        Set<String> walked = crawl("/en/", "/en/download/help");
        System.out.println("      從 /en/ 和 /en/download/help 跟著連結走過：" + walked);
        linkReport(T);
    }

    // ---- subscribe-page-description SD1：選方案那一頁的說明區塊（文字逐字照規格行為 2 的表；名稱照規格 F7） ----
    static final String AB = "[SD1] ", SP1 = "[SP1] ", SP2 = "[SP2] ";
    static final String ABOUT_ZH = "Trunifact 是 Windows 的桌面軟體，下載後安裝在你自己的電腦上執行。";
    static final String ABOUT_EN = "Trunifact is desktop software for Windows. You download it and run it on your own computer.";
    /** 第 1 句以外的每一列，由上到下：{標籤, 文字}；沒有標籤的列，標籤是空字串。 */
    static final String[][] ABOUT_ROWS_ZH = {
        {"", "寫下你想弄懂的事。Trunifact 為你網羅、整理資料，附上原文；想法由你自己寫。"},
        {"平台", "Windows 電腦上的桌面程式"},
        {"電腦台數", "1 台；在新的電腦啟用後，舊的那台停止使用"},
        {"用途", "學習區、資料區"},
        {"AI", "不包含。用你自己的 API key 或本機模型；AI 的費用直接付給 AI 服務"},
        {"", "付款之後"},
        {"", "授權碼會寄到你付款時填的 email。"},
        {"", "用信裡的連結下載 Trunifact 安裝檔。"},
        {"", "執行安裝檔。打開 Trunifact，貼上授權碼啟用。"},
        {"價格", "每月 US$5；含稅的實際金額以 Paddle 結帳畫面為準"},
        {"取消", "你可以隨時取消：到 Paddle 的客戶頁面取消。取消後不會再扣款，你可以用到這一期結束。"},
        {"退款", "每一次扣款後的 14 天內，你都可以申請退回那一次的全部金額，不需要說明原因。"},
        {"", "看 Trunifact 做什麼 →"}};
    static final String[][] ABOUT_ROWS_EN = {
        {"", "Write down what you want to understand. Trunifact gathers and organizes the material for you, with the source text attached; you write your own ideas."},
        {"Platform", "A desktop program for Windows computers"},
        {"Computers", "One computer; activating on a new computer stops the old one"},
        {"Use", "Learning zone, Data zone"},
        {"AI", "Not included. Use your own API key or a local model; you pay the AI service directly"},
        {"", "After you pay"},
        {"", "We send the license code to the email you used to pay."},
        {"", "Download the Trunifact installer from the link in the email."},
        {"", "Run the installer. Open Trunifact and paste your license code to activate it."},
        {"Price", "US$5 per month; the amount you actually pay, including tax, is the amount shown at Paddle's checkout"},
        {"Cancel", "You can cancel at any time on Paddle's customer page. After you cancel there are no more charges, and you can keep using Trunifact until the end of the current billing period."},
        {"Refunds", "Within 14 days after any charge, you can ask for the full amount of that charge back, without giving a reason."},
        {"", "See what Trunifact does →"}};
    /** 說明區塊的 HTML（subscribe-page-demo）：從 id=about 到頁卡結束（頁尾之前）；區塊在方案框上面或沒有區塊時是空字串。 */
    static String aboutOf(String page) {
        int a = page.indexOf("<div id=about>"), p = page.indexOf("id=plan-early-access"), b = a < 0 ? -1 : page.indexOf("</main><footer class=foot", a);
        return p >= 0 && a > p && b > a ? page.substring(a, b) : "";
    }
    /** 英文頁的中日韓文字（漢字、假名、注音）；標點不算。 */
    static final Pattern CJK_TEXT = Pattern.compile("[\\p{IsHan}\\p{IsHiragana}\\p{IsKatakana}\\p{IsBopomofo}]");
    static HttpResponse<byte[]> bytes(String method, String p) throws Exception {
        return http.send(HttpRequest.newBuilder(URI.create(base + p)).method(method, HttpRequest.BodyPublishers.noBody()).build(), HttpResponse.BodyHandlers.ofByteArray());
    }
    /** 區塊的文字：每一段標籤換成一個 |，跳脫的字元還原（' 寫成 &#39; 或原樣都可以）。 */
    static String aboutText(String block) {
        return block.replaceAll("\\s*(<[^>]*>\\s*)+", "|").replace("&#39;", "'").replace("&quot;", "\"").replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&");
    }
    /** 這一列在 from 之後的位置（整段相同才算）；沒有就是 -1。標籤和文字可以是兩個元素，也可以寫成「標籤：文字」。 */
    static int aboutRow(String text, String[] row, int from) {
        if (row[0].isEmpty()) return text.indexOf("|" + row[1] + "|", from);
        for (String sep : List.of("|", "：", ": ", "：|", ":|")) { int i = text.indexOf("|" + row[0] + sep + row[1] + "|", from); if (i >= 0) return i; }
        return -1;
    }
    static final String ST1 = "[ST1] ";
    /** 示範框後面已刪掉的功能說明（ST1）：每一句的開頭。 */
    static final List<String> GONE_ZH = List.of("程式先起草一份結構", "結構由幾個格組成", "上傳你自己的檔案。程式讀出", "腦力激盪區把主題拆成問題", "原文由程式取下，不是 AI 寫的", "AI 找出哪一句");
    static final List<String> GONE_EN = List.of("The program first drafts a structure", "A structure is made of slots", "Upload your own files. The program reads", "The Brainstorming zone breaks a topic into questions",
        "The program takes the source text. The AI does not write it.", "The AI finds which sentence");
    static final String W9 = "[W9] ";
    /** 0.0.3 拿掉的功能（tracking W9）：整個說明區塊，包括示範框和截圖的 alt，都不能再出現。 */
    static final List<String> OLD_ZH = List.of("腦力激盪", "彙整資訊", "匯出", "brief", "td-brain", "三張卡片");
    static final List<String> OLD_EN = List.of("brainstorm", "compiled information", "export", "brief", "td-brain", "three cards");
    static final List<String> NOW_ZH = List.of("開啟後先選區塊：學習區或資料區。</figcaption>", "<dt>你的資料</dt><dd>你的學習紀錄、提示、上傳的檔案、研究和查核的紀錄，都存在你的電腦上，不會送給我們。");
    static final List<String> NOW_EN = List.of("you first pick a zone: the Learning zone or the Data zone.</figcaption>", "<dt>Your data</dt><dd>Your learning records, prompts, uploaded files, research and checking records stay on your computer and are not sent to us.");
    /** 說明區塊去掉兩個示範框（<div class=td id=td-…> 到對應的 </div>）；框沒有成對關閉就丟例外。 */
    static String withoutDemos(String block) {
        for (int a; (a = block.indexOf("<div class=td id=td-")) >= 0; ) {
            Matcher m = Pattern.compile("<(/?)div\\b").matcher(block);
            int depth = 0, end = -1;
            for (int from = a; end < 0 && m.find(from); from = m.end()) { depth += m.group(1).isEmpty() ? 1 : -1; if (depth == 0) end = block.indexOf('>', m.end()) + 1; }
            if (end < 0) throw new IllegalStateException("示範框沒有關閉");
            block = block.substring(0, a) + block.substring(end);
        }
        return block;
    }
    static void aboutBlock(String site) throws Exception {
        for (boolean en : new boolean[] {false, true}) {
            String pre = en ? "/en" : "", path = pre + "/subscribe", first = en ? ABOUT_EN : ABOUT_ZH;
            String page = get(path).body(), block = aboutOf(page), text = aboutText(block);
            int h = page.indexOf("<h1>"), a = page.indexOf("<div id=about>"), b = page.indexOf("id=plan-early-access");
            check(SP1 + path + "：順序是標題 → 方案框 → 說明區塊", h >= 0 && b > h && a > b, "h1=" + h + " plan=" + b + " about=" + a);
            long steps = Pattern.compile("<li class=td-step id=").matcher(block).results().count();
            check(SP1 + path + "：兩段示範共 12 步都在 HTML 裡（學習區 7、資料區 5）", steps == 12
                && Pattern.compile("id=td-learn-[0-9]+>").matcher(block).results().count() == 7 && Pattern.compile("id=td-data-[0-9]+>").matcher(block).results().count() == 5, steps + " 步");
            for (String gone : en ? OLD_EN : OLD_ZH) check(W9 + path + "：整個說明區塊沒有舊產品的字", !block.isEmpty() && !block.toLowerCase(Locale.ROOT).contains(gone.toLowerCase(Locale.ROOT)), gone);
            for (String now : en ? NOW_EN : NOW_ZH) check(W9 + path + "：有兩個區塊的新文字", block.contains(now), now);
            check(SP1 + path + "：示範的 JS 在區塊裡，HTML 沒有預先加 is-live（關掉 JS 時每一步都看得到）", block.contains("<script>") && !block.replaceAll("(?s)<script>.*?</script>", "").contains("is-live"), "");
            String outer = withoutDemos(block), outerText = aboutText(outer);
            for (String gone : en ? GONE_EN : GONE_ZH) check(ST1 + path + "：示範框以外沒有這一句", !block.isEmpty() && !outerText.toLowerCase(Locale.ROOT).contains(gone.toLowerCase(Locale.ROOT)), gone);
            String intro = en ? "The two walkthroughs below use made-up data and follow Trunifact's screens and steps one by one." : "下面兩段示範用虛構的資料，照 Trunifact 的畫面和步驟一步一步演。";
            check(ST1 + path + "：引言只有一句", outerText.contains("|" + intro + "|"), intro);
            List<String> heads = Pattern.compile("<h3>([^<]*)</h3>").matcher(outer).results().map(m -> m.group(1)).toList();
            check(ST1 + path + "：兩個區塊標題和 id=about-included 都在，沒有別的 h3", outer.contains("<h2 id=about-included>") && heads.equals(en
                ? List.of("Learning zone: understand one thing", "Data zone: read your own files")
                : List.of("學習區：弄懂一件事", "資料區：讀你自己的檔案")), heads.toString());
            String img = pre + "/about/home-" + (en ? "en" : "zh") + ".jpg";
            check(SP1 + path + "：首頁截圖用 " + img + "，不是內嵌的 data:", block.contains("src='" + img + "?v=20261224-two-zone'") && !block.contains("data:image"), "");
            Path assetsDir = Paths.get(System.getProperty("jdk.launcher.sourcefile", "SelfTest.java")).toAbsolutePath().getParent().resolve("assets");
            HttpResponse<byte[]> ig = bytes("GET", img);
            check(SP1 + "GET " + img + " → 200 image/jpeg，內容和 assets/ 的檔一樣", ig.statusCode() == 200 && ig.headers().firstValue("Content-Type").orElse("").equals("image/jpeg")
                && Arrays.equals(ig.body(), Files.readAllBytes(assetsDir.resolve("home-" + (en ? "en" : "zh") + ".jpg"))), ig.statusCode() + " " + ig.headers().firstValue("Content-Type").orElse(""));
            HttpResponse<byte[]> ih = bytes("HEAD", img);
            check(SP2 + "HEAD " + img + " → 200 image/jpeg，沒有內容，Content-Length 和 GET 一樣", ih.statusCode() == 200 && ih.headers().firstValue("Content-Type").orElse("").equals("image/jpeg")
                && ih.body().length == 0 && ih.headers().firstValue("Content-Length").orElse("").equals(String.valueOf(ig.body().length)), ih.statusCode() + " " + ih.headers().firstValue("Content-Length").orElse("沒有 Content-Length"));
            String vis = textOf(page.replaceAll("(?s)<style>.*?</style>", "").replaceAll("<a id=lang-switch [^>]*>[^<]*</a>", ""));
            if (en) {
                Matcher cj = CJK_TEXT.matcher(vis);
                boolean found = cj.find();
                check(SP1 + path + "：切換語言的連結以外沒有中日韓文字（漢字、假名、注音）", !found, found ? vis.substring(Math.max(0, cj.start() - 10), Math.min(vis.length(), cj.end() + 10)) : "");
                Matcher ar = Pattern.compile("(?i)article").matcher(page);
                boolean art = ar.find();
                check(SP1 + path + "：整頁沒有 article（D11）", !art, art ? page.substring(Math.max(0, ar.start() - 30), Math.min(page.length(), ar.end() + 30)) : "");
            } else {
                check(SP1 + path + "：整頁沒有 W 詞和「成品」（D11、D13）", !page.contains("\u6587\u7AE0") && !page.contains("成品"), "");
            }
            HttpResponse<String> root = get(pre + "/");
            String landed = get(root.headers().firstValue("Location").orElse("/nope")).body();
            check(AB + "GET " + pre + "/ 轉到的那一頁有同一個說明區塊", !block.isEmpty() && aboutOf(landed).equals(block), root.statusCode() + " " + root.headers().firstValue("Location").orElse(""));
            check(AB + path + "：第 1 句逐字相同", block.contains("<p class=what id=about-software>" + first + "</p>"), first);
            int at = text.indexOf("|" + first + "|");
            boolean ordered = at >= 0;
            for (String[] row : en ? ABOUT_ROWS_EN : ABOUT_ROWS_ZH) {
                String shown = row[0].isEmpty() ? row[1] : row[0] + (en ? ": " : "：") + row[1];
                check(AB + path + "：有這一列，逐字相同", aboutRow(text, row, 0) >= 0, shown);
                int next = ordered ? aboutRow(text, row, at + 1) : -1;
                ordered = next > at;
                at = next;
            }
            check(AB + path + "：每一列由上到下的順序和規格的表相同", ordered, "");
            check(AB + pre + "/checkout?plan=early-access 沒有說明區塊（只有選方案那一頁有）", !block.isEmpty() && !get(pre + "/checkout?plan=early-access").body().contains("id=about"), block.isEmpty() ? "選方案那一頁也沒有區塊" : "");
            if (!en) check(AB + path + "：說明區塊用「你」，沒有「您」", !block.isEmpty() && !block.contains("您"), block.isEmpty() ? "沒有區塊" : "");
        }
        aboutLinks(site);
        headCheck();
    }
    /** HEAD（subscribe-page-demo 行為 7）：GET 回 200 的公開頁面，HEAD 也回 200、同樣的 Content-Type 和 Content-Length、沒有內容；其他路徑的 HEAD 照舊 404。 */
    static void headCheck() throws Exception {
        for (String p : List.of("/subscribe", "/en/subscribe", "/checkout?plan=early-access", "/en/checkout?plan=early-access", "/download/help", "/en/download/help", "/download/help/edge-1.png")) {
            HttpResponse<byte[]> g = bytes("GET", p), h = bytes("HEAD", p);
            String gt = g.headers().firstValue("Content-Type").orElse(""), ht = h.headers().firstValue("Content-Type").orElse("");
            check(SP2 + "HEAD " + p + " → 和 GET 一樣是 200、同樣的 Content-Type 和 Content-Length，沒有內容", g.statusCode() == 200 && h.statusCode() == 200 && gt.equals(ht) && h.body().length == 0
                && h.headers().firstValue("Content-Length").orElse("").equals(String.valueOf(g.body().length)), g.statusCode() + "/" + h.statusCode() + " " + ht);
        }
        for (String p : List.of("/", "/en/")) {
            HttpResponse<byte[]> g = bytes("GET", p), h = bytes("HEAD", p);
            check(SP2 + "HEAD " + p + " → 和 GET 一樣的轉址", h.statusCode() == g.statusCode() && h.headers().firstValue("Location").equals(g.headers().firstValue("Location")) && h.body().length == 0, g.statusCode() + "/" + h.statusCode());
        }
        // 不能因此變寬：這些路徑的 HEAD 照舊 404（不是當成 GET 處理）
        for (String p : List.of("/thanks?t=x", "/thanks/status?t=x", "/billing", "/download", "/download/Trunifact-0.0.0-selftest.exe", "/api/key", "/admin/state", "/nope")) {
            check(SP2 + "HEAD " + p + "（主埠）→ 404，沒有當成 GET", bytes("HEAD", p).statusCode() == 404, "");
        }
    }
    /** 產品頁連結的網域是 --site-url（F4）：預設值和重啟時給的值各查一次，寫死網域就不會過。 */
    static void aboutLinks(String site) throws Exception {
        for (String pre : List.of("", "/en")) {
            Matcher m = Pattern.compile("<a id=about-product href='([^']*)'").matcher(aboutOf(get(pre + "/subscribe").body()));
            String href = m.find() ? m.group(1) : "沒有連結", want = site + pre + "/products/content";
            check(AB + pre + "/subscribe：產品頁連結連到 " + want, href.equals(want), href);
        }
    }

    /** 驗證碼限速（PL2、D17）：伺服器用 --otp-min-gap-seconds <gap> --otp-max-per-hour 5 啟動。客戶和非客戶的 email 同時走一遍。 */
    static void throttle(Path memo, int gap) throws Exception {
        String[] m = Files.readString(memo).split("\n");
        String sub = m[2], i4 = install();
        String email = get("/admin/state").body().replaceAll("(?s).*\"id\":\"" + sub + "\",\"email\":\"([^\"]+)\".*", "$1");
        String nobody = "nobody-throttle@example.com", other = "other-throttle@example.com";
        long m0 = mails();
        expect("[PL2] 限速：客戶第 1 次 → 200", start(email), 200, "{\"ok\":true}");
        check("[PL2] 限速：客戶第 1 次寫一封信", mails() == m0 + 1, "");
        String otp1 = otpFromMail();
        expect("[PL2] 限速：非客戶第 1 次 → 200", start(nobody), 200, "{\"ok\":true}");
        HttpResponse<String> c2 = start(email), n2 = start(nobody);
        System.out.println("      間隔內第 2 次：" + c2.statusCode() + " " + c2.body() + " Retry-After: " + c2.headers().firstValue("Retry-After").orElse("-"));
        check("[PL2] 限速：客戶間隔內第 2 次 → 429 {\"error\":\"too-many-requests\",\"retry_after\":N}，N 在 1.." + gap + "，有 Retry-After 標頭",
            c2.statusCode() == 429 && c2.body().matches("\\{\"error\":\"too-many-requests\",\"retry_after\":[1-" + gap + "]\\}") && c2.headers().firstValue("Retry-After").isPresent(), brief(c2));
        check("[PL2] 限速：非客戶間隔內第 2 次 → 同樣的 429（不透露誰是客戶）", n2.statusCode() == 429 && n2.body().replaceAll("\\d+", "N").equals(c2.body().replaceAll("\\d+", "N")), brief(n2));
        check("[PL2] 限速：大寫加空白的同一個 email 也算同一個 → 429", start("  " + email.toUpperCase(Locale.ROOT) + " ").statusCode() == 429, "");
        check("[PL2] 限速：不同的 email 不受影響 → 200", start(other).statusCode() == 200, "");
        check("[PL2] 限速：被擋的請求沒有寫信", mails() == m0 + 1, (mails() - m0) + " 封");
        for (int k = 2; k <= 5; k++) {
            Thread.sleep(gap * 1000L + 200);
            long before = mails();
            HttpResponse<String> c = start(email), n = start(nobody);
            check("[PL2] 限速：隔 " + gap + " 秒後第 " + k + " 次 → 客戶 200、寫一封信；非客戶 200", c.statusCode() == 200 && n.statusCode() == 200 && mails() == before + 1, c.statusCode() + "/" + n.statusCode());
        }
        String otp5 = otpFromMail();
        Thread.sleep(gap * 1000L + 200);
        long before = mails();
        HttpResponse<String> c6 = start(email), n6 = start(nobody);
        long ra = c6.statusCode() == 429 ? Long.parseLong(c6.body().replaceAll("\\D", "")) : -1;
        System.out.println("      一小時第 6 次：" + c6.statusCode() + " " + c6.body());
        check("[PL2] 限速：一小時內第 6 次 → 429，retry_after 接近 3600", c6.statusCode() == 429 && ra > 3500 && ra <= 3600, brief(c6));
        check("[PL2] 限速：非客戶第 6 次 → 同樣的 429", n6.statusCode() == 429 && n6.body().replaceAll("\\d+", "N").equals(c6.body().replaceAll("\\d+", "N")), brief(n6));
        check("[PL2] 限速：第 6 次沒有寫信", mails() == before, "");
        check("[PL2] 限速：不同的 email 第 2 次（隔了間隔）→ 200", start(other).statusCode() == 200, "");
        check("[PL2] 限速：第 1 個驗證碼已被第 5 個取代 → bad-otp", finish(email, otp1, i4).body().equals("{\"error\":\"bad-otp\"}"), "");
        check("[PL2] 限速：被擋之後，最後寄出的驗證碼還能用 → 200", keyOk(finish(email, otp5, i4), sub, i4), "");
        check("全部回應都沒有 Set-Cookie", cookies == 0, cookies + " 個");
        System.out.println("RESULT throttle pass=" + pass + " fail=" + fail);
        System.exit(fail == 0 ? 0 : 1);
    }

    static boolean posixFs(Path p) {
        try { return Files.getFileStore(p.toAbsolutePath().getParent()).supportsFileAttributeView(java.nio.file.attribute.PosixFileAttributeView.class); }
        catch (Exception e) { return false; }
    }
    /** 私鑰檔權限：POSIX 檔案系統上要是 600；不支援時伺服器略過、照樣啟動，紀錄寫 skipped。 */
    static void keyFilePerms(String which, Path privFile) throws Exception {
        String log = Files.readString(data.resolve("server.log"), StandardCharsets.UTF_8);
        if (posixFs(privFile)) {
            String perms = java.nio.file.attribute.PosixFilePermissions.toString(Files.getPosixFilePermissions(privFile));
            System.out.println("      私鑰檔權限（POSIX）：" + perms);
            check("[PL3] " + which + "私鑰檔只有擁有者可讀寫（rw-------）", perms.equals("rw-------"), perms);
        } else {
            System.out.println("      檔案系統不支援 POSIX 權限，只檢查伺服器略過、照樣啟動");
            check("[PL3] 不支援 POSIX 權限：伺服器略過設權限、照樣啟動（紀錄寫 KEYFILE perms skipped）", log.contains("KEYFILE perms skipped") && !log.contains("KEYFILE perms failed"), "");
        }
    }

    /** 重啟之後：金鑰對沒重新產生、訂閱還在、有效期回到 1 天；伺服器用 --otp-seconds 2 啟動，測驗證碼過期。 */
    static void afterRestart(Path pubFile, Path privFile, Path memo) throws Exception {
        String[] m = Files.readString(memo).split("\n");
        String i2 = m[0], i3 = m[1], sub = m[2], code = m[3];
        check("重啟後公鑰檔沒變", sha(pubFile).equals(m[4]), "");
        keyFilePerms("已經存在的（重啟前改成 644）", privFile);
        check("重啟後私鑰檔沒變（沒重新產生金鑰對）", sha(privFile).equals(m[5]), "");
        HttpResponse<String> k = key(i2);
        check("重啟後已啟用的安裝換得到金鑰，用原來的公鑰驗得過", keyOk(k, sub, i2), brief(k));
        String pl = part(j(k.body(), "key"), 1);
        check("重啟後有效期是預設的 86400", num(pl, "exp") - num(pl, "iat") == 86400, "");
        expectErr("重啟後被取代的安裝還是 install-replaced", key(i3), 403, "install-replaced");
        check("重啟後訂閱和授權碼還在", get("/admin/state").body().contains("\"code\":\"" + code + "\""), "");
        check("[PL1] 重啟時給 --site-url https://site.example.test → 頁尾連到那個網址", footerOk(get("/subscribe").body(), "https://site.example.test"), "");
        aboutLinks("https://site.example.test");
        String email = get("/admin/state").body().replaceAll("(?s).*\"id\":\"" + sub + "\",\"email\":\"([^\"]+)\".*", "$1");
        start(email); String otp = otpFromMail();
        Thread.sleep(3000);
        expectErr("驗證碼過期（這次伺服器用 2 秒）→ 403 bad-otp", finish(email, otp, i3), 403, "bad-otp");
        start(email); String otp2 = otpFromMail();
        check("馬上用新的驗證碼 → 200（上一個是過期，不是打錯）", keyOk(finish(email, otp2, i3), sub, i3), "");
        check("全部回應都沒有 Set-Cookie", cookies == 0, cookies + " 個");
        System.out.println("RESULT pass=" + pass + " fail=" + fail);
        System.exit(fail == 0 ? 0 : 1);
    }

    // =====================================================================================================
    // Paddle 模式的自測（規格 paddle-checkout 行為 1–16、介面 /billing）。不連真的 Paddle、不用網路：
    // 這裡開一個假的 Paddle API（只聽 127.0.0.1、隨機埠），自己啟動伺服器（--mode paddle），用本機的 secret 簽通知。
    // 伺服器的程序由這裡啟動和停止（只停自己啟動的那一個）。
    // =====================================================================================================
    // =====================================================================================================
    // 寄信的自測（paddle-live PL2）：開一個假的 Cloudflare Email Sending API（127.0.0.1，主埠 + 4），
    // 自己用假付款模式啟動伺服器（環境變數 CF_ACCOUNT_ID、CF_EMAIL_API_TOKEN 是假值），檢查送出的請求。
    // 也測：寄信失敗、只有一個環境變數時寫成檔案、預設限速 60 秒、說明頁的截圖不見時。不連網路、不真的寄信。
    // =====================================================================================================
    static final class MailTest {
        static final String ACCOUNT = "acc_selftest", TOKEN = "cf_selftest_mail_token", PUB = "https://trunifact.example.test";
        static int port;
        static Process server;
        static Path lsrc;
        static com.sun.net.httpserver.HttpServer api;
        static final List<String[]> got = Collections.synchronizedList(new ArrayList<>()); // {路徑, Authorization, Content-Type, body}
        static volatile int failWith = 0;

        static void apiHandle(com.sun.net.httpserver.HttpExchange ex) throws java.io.IOException {
            String body = new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            got.add(new String[]{ex.getRequestMethod() + " " + ex.getRequestURI().getPath(), ex.getRequestHeaders().getFirst("Authorization"), ex.getRequestHeaders().getFirst("Content-Type"), body});
            int code; String res;
            if (failWith != 0) { code = failWith; res = "{\"success\":false,\"errors\":[{\"code\":10002,\"message\":\"email.sending.error.internal_server\"}],\"messages\":[],\"result\":null}"; }
            else if (!("Bearer " + TOKEN).equals(ex.getRequestHeaders().getFirst("Authorization"))) { code = 401; res = "{\"success\":false,\"errors\":[{\"code\":10101,\"message\":\"email.sending.error.authentication.unauthorized\"}],\"messages\":[],\"result\":null}"; }
            else { code = 200; res = "{\"success\":true,\"errors\":[],\"messages\":[],\"result\":{\"message_id\":\"<selftest-" + got.size() + "@example.test>\",\"delivered\":[\"x\"],\"permanent_bounces\":[],\"queued\":[],\"suppressed_recipients\":[]}}"; }
            byte[] o = res.getBytes(StandardCharsets.UTF_8);
            ex.getResponseHeaders().add("Content-Type", "application/json");
            ex.sendResponseHeaders(code, o.length);
            try (var os = ex.getResponseBody()) { os.write(o); }
        }
        static void startServer(Map<String, String> env, String... extra) throws Exception {
            String jexe = ProcessHandle.current().info().command().orElse("java");
            List<String> cmd = new ArrayList<>(List.of(jexe, lsrc.toString(), "--port", "" + port, "--data", data.toString(), "--public-url", PUB,
                "--mail-api", "http://127.0.0.1:" + api.getAddress().getPort() + "/client/v4"));
            cmd.addAll(List.of(extra));
            ProcessBuilder pb = new ProcessBuilder(cmd);
            pb.environment().remove("CF_ACCOUNT_ID"); pb.environment().remove("CF_EMAIL_API_TOKEN");
            pb.environment().putAll(env);
            pb.redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.appendTo(data.resolve("server.out").toFile()));
            server = pb.start();
            for (int i = 0; i < 300; i++) {
                try { if (get("/admin/state").statusCode() == 200) return; } catch (java.io.IOException e) { /* 還沒好 */ }
                if (!server.isAlive()) break;
                Thread.sleep(100);
            }
            throw new IllegalStateException("寄信自測的伺服器沒有啟動；看 " + data.resolve("server.out"));
        }
        static void stopServer() throws Exception { if (server != null && server.isAlive()) { server.destroyForcibly(); server.waitFor(); } server = null; }
        /** 等假 API 收到第 n 個請求（寄信是另一個執行緒做的），最多 10 秒。 */
        static String[] waitGot(int n) throws Exception {
            for (int i = 0; i < 100 && got.size() < n; i++) Thread.sleep(100);
            return got.size() >= n ? got.get(n - 1) : null;
        }
        static String pay(String email) throws Exception {
            HttpResponse<String> p = form("/pay", "plan=early-access&email=" + URLEncoder.encode(email, StandardCharsets.UTF_8));
            return get(p.headers().firstValue("Location").orElse("/x")).body();
        }
        /** S6 之後紀錄分成 server.log 和 requests.log；這裡的檢查不管在哪一個檔，兩個都讀（分檔另外在 --limits 測）。 */
        static String serverLog() throws Exception { return Files.readString(data.resolve("server.log"), StandardCharsets.UTF_8) + (Files.exists(data.resolve("requests.log")) ? Files.readString(data.resolve("requests.log"), StandardCharsets.UTF_8) : ""); }

        static void run(int p, Path dataDir) throws Exception {
            port = p; base = "http://127.0.0.1:" + port; adminBase = "http://127.0.0.1:" + (port + 2);
            data = dataDir.toAbsolutePath(); Files.createDirectories(data);
            lsrc = Paths.get(System.getProperty("jdk.launcher.sourcefile", "SelfTest.java")).toAbsolutePath().getParent().resolve("LicenseServer.java");
            api = com.sun.net.httpserver.HttpServer.create(new java.net.InetSocketAddress("127.0.0.1", port + 4), 20);
            api.createContext("/", MailTest::apiHandle); api.start();
            try { tests(); } finally { stopServer(); api.stop(0); }
            Path dump = data.resolve("mail-api-requests.txt");
            StringBuilder b = new StringBuilder();
            for (String[] g : got) b.append(g[0]).append("\nAuthorization: ").append(g[1] == null ? "-" : g[1].replace(TOKEN, "<CF_EMAIL_API_TOKEN>")).append("\nContent-Type: ").append(g[2]).append("\n").append(g[3]).append("\n\n");
            Files.writeString(dump, b.toString(), StandardCharsets.UTF_8);
            System.out.println("RESULT mail pass=" + pass + " fail=" + fail + "（假 API 收到的請求，token 已遮：" + dump + "）");
            System.exit(fail == 0 ? 0 : 1);
        }

        static void tests() throws Exception {
            Files.createDirectories(data.resolve("downloads"));
            Files.write(data.resolve("downloads/Trunifact-0.0.0-mail.exe"), new byte[]{1, 2, 3});
            startServer(Map.of("CF_ACCOUNT_ID", ACCOUNT, "CF_EMAIL_API_TOKEN", TOKEN));
            check("[PL2] 兩個環境變數都有 → 紀錄寫寄信方式 cloudflare、寄件人預設 qilinfish@qilinfish.com", serverLog().contains("mail=cloudflare") && serverLog().contains("from=qilinfish@qilinfish.com"), "");
            long files0; try (var s = Files.list(data.resolve("outbox"))) { files0 = s.count(); }
            String email = "mail+" + System.currentTimeMillis() + "@example.com";
            String th = pay(email);
            String code = th.replaceAll("(?s).*id=license-code>([A-Z0-9-]+)<.*", "$1");
            String[] r1 = waitGot(1);
            check("[PL2] 付款後向假 API 送出一個請求：POST /client/v4/accounts/<CF_ACCOUNT_ID>/email/sending/send",
                r1 != null && r1[0].equals("POST /client/v4/accounts/" + ACCOUNT + "/email/sending/send"), r1 == null ? "沒收到" : r1[0]);
            check("[PL2] 請求帶 Authorization: Bearer <CF_EMAIL_API_TOKEN>、Content-Type: application/json", r1 != null && ("Bearer " + TOKEN).equals(r1[1]) && r1[2] != null && r1[2].startsWith("application/json"), "");
            Object j = r1 == null ? null : LicenseJson.parse(r1[3]);
            check("[PL2] 請求的 from、to、subject 對", j instanceof Map<?, ?> m && "qilinfish@qilinfish.com".equals(m.get("from")) && email.equals(m.get("to")) && "Your Trunifact license code".equals(m.get("subject")), r1 == null ? "" : r1[3].substring(0, Math.min(120, r1[3].length())));
            String text = j instanceof Map<?, ?> m ? String.valueOf(m.get("text")) : "";
            check("[PL2] 內文有授權碼、固定的下載連結 <public-url>/download、說明頁連結、文字步驟", text.contains("License code: " + code) && text.contains("Download the installer: " + PUB + "/download\n")
                && text.contains("Help with screenshots: " + PUB + "/en/download/help") && text.contains("Keep anyway") && text.contains("Download suspicious file"), code);
            check("[SE4] 經 API 寄的授權碼信也是英文，沒有中文字", !text.isEmpty() && !CJK.matcher(text).find(), "");
            Files.writeString(data.resolve("mail-code-text.txt"), text, StandardCharsets.UTF_8);
            long files1; try (var s = Files.list(data.resolve("outbox"))) { files1 = s.count(); }
            check("[PL2] 真的寄出時不寫成檔案", files1 == files0, files1 + " 個檔");
            check("[PL2] 完成頁的連結用 --public-url：下載 <public-url>/download、說明頁 <public-url>/download/help", th.contains("href='" + PUB + "/download'") && th.contains("href='" + PUB + "/download/help'"), "");
            for (int i = 0; i < 50 && !serverLog().contains("sent message_id="); i++) Thread.sleep(100);
            check("[PL2] 紀錄寫寄出和 message_id", serverLog().contains("MAIL code to=" + email + " sent message_id=<selftest-1@example.test>"), "");

            // 驗證碼信 + 預設限速（60 秒、5 次）
            HttpResponse<String> s1 = start(email);
            String[] r2 = waitGot(2);
            Object j2 = r2 == null ? null : LicenseJson.parse(r2[3]);
            check("[PL2] 驗證碼信也經假 API 寄出（subject「Your Trunifact verification code」，內文 8 個英數字的驗證碼，S2）", s1.statusCode() == 200 && j2 instanceof Map<?, ?> m2 && "Your Trunifact verification code".equals(m2.get("subject"))
                && String.valueOf(m2.get("text")).matches("(?s)Verification code: [A-Z2-9]{4}-[A-Z2-9]{4}\n.*"), s1.statusCode() + "");
            HttpResponse<String> s2 = start(email);
            long ra = s2.statusCode() == 429 ? Long.parseLong(s2.body().replaceAll("\\D", "")) : -1;
            System.out.println("      預設限速，60 秒內第 2 次：" + s2.statusCode() + " " + s2.body() + " Retry-After: " + s2.headers().firstValue("Retry-After").orElse("-"));
            check("[PL2] 預設限速：60 秒內第 2 次 → 429，retry_after 是 59 或 60 秒", s2.statusCode() == 429 && (ra == 59 || ra == 60)
                && s2.body().equals("{\"error\":\"too-many-requests\",\"retry_after\":" + ra + "}") && s2.headers().firstValue("Retry-After").orElse("").equals("" + ra), brief(s2));
            check("[PL2] 被限速的請求沒有寄信", waitGot(3) == null, got.size() + " 個請求");
            check("[PL2] 不同的 email 不受影響 → 200", start("mail-other+" + System.currentTimeMillis() + "@example.com").statusCode() == 200, "");

            // 寄信失敗：授權碼照樣產生，紀錄寫失敗，信存成 -failed 檔
            failWith = 500;
            String email2 = "mailfail+" + System.currentTimeMillis() + "@example.com";
            String th2 = pay(email2);
            String code2 = th2.replaceAll("(?s).*id=license-code>([A-Z0-9-]+)<.*", "$1");
            for (int i = 0; i < 100 && !serverLog().contains("MAIL-ERR code to=" + email2); i++) Thread.sleep(100);
            failWith = 0;
            check("[PL2] 寄信失敗時完成頁照樣顯示授權碼", code2.matches("TRUN-[A-Z2-9]{4}-[A-Z2-9]{4}-[A-Z2-9]{4}"), code2);
            check("[PL2] 寄信失敗時用這個授權碼啟用 → 200", keyOk2(actCode(code2, install())), "");
            String errLine = serverLog().lines().filter(l -> l.contains("MAIL-ERR code to=" + email2)).findFirst().orElse("");
            System.out.println("      " + errLine);
            check("[PL2] 寄信失敗留下紀錄（狀態碼和錯誤訊息）", errLine.contains("cloudflare -> 500") && errLine.contains("email.sending.error.internal_server"), "");
            Path failed;
            try (var st = Files.list(data.resolve("outbox"))) { failed = st.filter(f -> f.getFileName().toString().endsWith("-code-failed.txt")).findFirst().orElse(null); }
            check("[PL2] 寄失敗的信存成 outbox/<時間>-code-failed.txt（可以手動補寄）", failed != null && Files.readString(failed, StandardCharsets.UTF_8).contains(code2), failed == null ? "沒有" : failed.getFileName().toString());

            // 說明頁的截圖不見：說明頁照樣 200，只有文字；圖片 404
            stopServer();
            startServer(Map.of("CF_ACCOUNT_ID", ACCOUNT, "CF_EMAIL_API_TOKEN", TOKEN), "--assets", data.resolve("no-such-assets").toString(), "--mail-from", "orders@example.test");
            HttpResponse<String> help = get("/download/help");
            check("[PL2] assets/ 不見時說明頁照樣 200，Edge 和 Chrome 的文字步驟都在，沒有 <img>", help.statusCode() == 200 && help.body().contains("仍要保留") && help.body().contains("下載可疑的檔案") && !help.body().contains("<img"), help.statusCode() + "");
            check("[PL2] assets/ 不見時圖片網址回 404，紀錄寫 HELP missing", get("/download/help/edge-1.png").statusCode() == 404 && serverLog().contains("HELP missing"), "");
            int n0 = got.size();
            String email3 = "mailfrom+" + System.currentTimeMillis() + "@example.com";
            pay(email3);
            String[] r3 = waitGot(n0 + 1);
            Object j3 = r3 == null ? null : LicenseJson.parse(r3[3]);
            check("[PL2] --mail-from 改寄件人", j3 instanceof Map<?, ?> m3 && "orders@example.test".equals(m3.get("from")) && email3.equals(m3.get("to")), "");

            // 只有一個環境變數 → 寫成檔案，不打 API
            stopServer();
            startServer(Map.of("CF_ACCOUNT_ID", ACCOUNT));
            int n1 = got.size();
            long f0; try (var s = Files.list(data.resolve("outbox"))) { f0 = s.filter(f -> f.toString().endsWith("-code.txt")).count(); }
            pay("mailfile+" + System.currentTimeMillis() + "@example.com");
            Thread.sleep(500);
            long f1; try (var s = Files.list(data.resolve("outbox"))) { f1 = s.filter(f -> f.toString().endsWith("-code.txt")).count(); }
            check("[PL2] 只有 CF_ACCOUNT_ID（少 CF_EMAIL_API_TOKEN）→ 寫成檔案，不打 API", f1 == f0 + 1 && got.size() == n1 && serverLog().contains("mail=file"), "檔 " + f0 + "→" + f1 + "，請求 " + (got.size() - n1));
            stopServer();
            startServer(Map.of("CF_EMAIL_API_TOKEN", TOKEN));
            pay("mailfile2+" + System.currentTimeMillis() + "@example.com");
            Thread.sleep(500);
            long f2; try (var s = Files.list(data.resolve("outbox"))) { f2 = s.filter(f -> f.toString().endsWith("-code.txt")).count(); }
            check("[PL2] 只有 CF_EMAIL_API_TOKEN（少 CF_ACCOUNT_ID）→ 寫成檔案，不打 API", f2 == f1 + 1 && got.size() == n1, "");
            stopServer();
            downloadTests();

            String logs = serverLog() + Files.readString(data.resolve("server.out"), StandardCharsets.ISO_8859_1);
            check("[PL2] 紀錄裡沒有寄信的 token", !logs.contains(TOKEN), "");
            check("全部回應都沒有 Set-Cookie", cookies == 0, cookies + " 個");
        }
        /** paddle-live PL3：GET /download 轉到目前發行的檔案。 */
        static void downloadTests() throws Exception {
            StringBuilder ev = new StringBuilder();
            // 1. 沒有 --release-url：302 到本機 downloads/ 裡最新的安裝檔
            Files.write(data.resolve("downloads/Trunifact-0.0.1.exe"), new byte[]{4, 5, 6, 7});
            startServer(Map.of());
            HttpResponse<String> r = get("/download");
            ev.append(hdr("沒有 --release-url", r));
            check("[PL3] 沒有 --release-url：GET /download → 302 到本機 /download/<最新的安裝檔>，Cache-Control: no-store",
                r.statusCode() == 302 && r.headers().firstValue("Location").orElse("").equals("/download/Trunifact-0.0.1.exe") && r.headers().firstValue("Cache-Control").orElse("").equals("no-store"),
                r.statusCode() + " " + r.headers().firstValue("Location").orElse("-"));
            HttpResponse<byte[]> f = http.send(HttpRequest.newBuilder(URI.create(base + r.headers().firstValue("Location").orElse("/x"))).build(), HttpResponse.BodyHandlers.ofByteArray());
            check("[PL3] 跟著轉址下載得到那個檔案", f.statusCode() == 200 && Arrays.equals(f.body(), new byte[]{4, 5, 6, 7}), f.statusCode() + "");
            String th = pay("dl+" + System.currentTimeMillis() + "@example.com");
            check("[PL3] 完成頁的下載按鈕是 <public-url>/download", th.contains("id=download href='" + PUB + "/download'"), "");
            Thread.sleep(300);
            Path latest; try (var s = Files.list(data.resolve("outbox"))) { latest = s.filter(x -> x.toString().endsWith("-code.txt")).max(Comparator.naturalOrder()).orElse(null); }
            check("[PL3] 信的下載連結是 <public-url>/download", latest != null && Files.readString(latest, StandardCharsets.UTF_8).contains("Download the installer: " + PUB + "/download\n"), "");
            stopServer();
            // 2. 給 --release-url：302 到那個網址（本機有安裝檔也一樣）
            String rel = "https://github.com/example/trunifact/releases/download/v0.0.1/Trunifact-0.0.1.exe";
            startServer(Map.of(), "--release-url", rel);
            r = get("/download");
            ev.append(hdr("--release-url " + rel, r));
            check("[PL3] 給 --release-url：GET /download → 302 到那個網址，Cache-Control: no-store",
                r.statusCode() == 302 && r.headers().firstValue("Location").orElse("").equals(rel) && r.headers().firstValue("Cache-Control").orElse("").equals("no-store"),
                r.statusCode() + " " + r.headers().firstValue("Location").orElse("-"));
            check("[PL3] 紀錄寫 release-url 和轉址", serverLog().contains("release-url=" + rel) && serverLog().contains("DOWNLOAD-REDIRECT " + rel), "");
            stopServer();
            // 3. 給 --release-url、本機沒有安裝檔：完成頁照樣有下載按鈕
            Path dl = data.resolve("downloads");
            try (var s = Files.list(dl)) { for (Path x : s.toList()) Files.delete(x); }
            startServer(Map.of(), "--release-url", rel);
            th = pay("dl2+" + System.currentTimeMillis() + "@example.com");
            check("[PL3] 只有 --release-url（本機沒有安裝檔）：完成頁有下載按鈕", th.contains("id=download href='" + PUB + "/download'") && !th.contains("no-installer"), "");
            stopServer();
            // 4. 兩者都沒有：404 頁
            startServer(Map.of());
            r = get("/download");
            ev.append(hdr("兩者都沒有", r));
            check("[PL3] 沒有 --release-url、本機也沒有安裝檔：GET /download → 404「找不到安裝檔」", r.statusCode() == 404 && r.body().contains("安裝檔還沒放上來"), r.statusCode() + "");
            stopServer();
            Files.writeString(data.resolve("download-headers.txt"), ev.toString(), StandardCharsets.UTF_8);
            System.out.print(ev);
        }
        static String hdr(String label, HttpResponse<String> r) {
            StringBuilder b = new StringBuilder("      [" + label + "] GET /download → " + r.statusCode() + "\n");
            for (String h : List.of("Location", "Cache-Control")) b.append("        ").append(h).append(": ").append(r.headers().firstValue(h).orElse("-")).append("\n");
            return b.toString();
        }
        static boolean keyOk2(HttpResponse<String> r) { return r.statusCode() == 200 && j(r.body(), "key") != null; }
    }
    /** 解析 JSON（SelfTest 用；和伺服器的解析器分開，避免共用程式碼掩蓋錯誤）。 */
    static final class LicenseJson {
        static Object parse(String s) {
            try {
                var engine = new Object() {
                    int i = 0;
                    void ws() { while (i < s.length() && Character.isWhitespace(s.charAt(i))) i++; }
                    Object val() {
                        ws(); char c = s.charAt(i);
                        if (c == '{') { i++; Map<String, Object> m = new LinkedHashMap<>(); ws(); if (s.charAt(i) == '}') { i++; return m; }
                            while (true) { ws(); String k = str(); ws(); i++; m.put(k, val()); ws(); if (s.charAt(i++) == ',') continue; return m; } }
                        if (c == '[') { i++; List<Object> l = new ArrayList<>(); ws(); if (s.charAt(i) == ']') { i++; return l; }
                            while (true) { l.add(val()); ws(); if (s.charAt(i++) == ',') continue; return l; } }
                        if (c == '"') return str();
                        int st = i; while (i < s.length() && ",}] \n\r\t".indexOf(s.charAt(i)) < 0) i++;
                        return s.substring(st, i);
                    }
                    String str() {
                        i++; StringBuilder b = new StringBuilder();
                        while (true) { char c = s.charAt(i++); if (c == '"') return b.toString(); if (c != '\\') { b.append(c); continue; }
                            char e = s.charAt(i++);
                            switch (e) { case 'n' -> b.append('\n'); case 't' -> b.append('\t'); case 'r' -> b.append('\r'); case 'u' -> { b.append((char) Integer.parseInt(s.substring(i, i + 4), 16)); i += 4; } default -> b.append(e); } }
                    }
                };
                return engine.val();
            } catch (RuntimeException e) { return null; }
        }
    }

    static final class PaddleTest {
        static final String KEY = "pdl_sdbx_selftest", TOKEN = "test_selftest_client_token", SECRET = "pdl_ntfset_selftest_secret";
        static final String LIVE_KEY = "pdl_live_selftest", LIVE_TOKEN = "live_selftest_client_token";
        static String key = KEY, token = TOKEN; // 這次啟動伺服器用的 key 和 token；假的 Paddle API 只認 key
        static final String PRICE = "pri_selftest", OTHER_PRICE = "pri_otherproduct", PORTAL = "https://portal.example.test/cpl_selftest";
        static int port, wport;
        static Process server;
        static Path conf, lsrc;
        static long clock = Instant.now().getEpochSecond() - 3600; // 假的 updated_at，一次加 1 秒
        static String nextTime() { return Instant.ofEpochSecond(++clock).toString(); }

        // ---------- 假的 Paddle API ----------
        static final class FSub {
            String id, status = "active", customer, updated, price = PRICE, sched, order;
            String json() {
                return "{\"id\":\"" + id + "\",\"status\":\"" + status + "\",\"customer_id\":\"" + customer + "\",\"updated_at\":\"" + updated + "\""
                    + ",\"scheduled_change\":" + (sched == null ? "null" : "{\"action\":\"" + sched + "\",\"effective_at\":\"2027-01-06T00:00:00Z\",\"resume_at\":null}")
                    + ",\"items\":[{\"status\":\"active\",\"quantity\":1,\"price\":{\"id\":\"" + price + "\",\"product_id\":\"pro_selftest\"}}]"
                    + ",\"custom_data\":" + (order == null ? "null" : "{\"order\":\"" + order + "\"}") + "}";
            }
        }
        static final Map<String, String> customers = new LinkedHashMap<>();      // ctm → email
        static final Map<String, FSub> fsubs = new LinkedHashMap<>();
        static volatile boolean apiFails = false;
        static int apiCalls = 0, seq = 0;
        static com.sun.net.httpserver.HttpServer api;

        static synchronized String customer(String email) {
            for (var e : customers.entrySet()) if (e.getValue().equals(email)) return e.getKey();
            String id = "ctm_selftest" + (++seq); customers.put(id, email); return id;
        }
        static synchronized FSub fsub(String email, String order) {
            FSub s = new FSub(); s.id = "sub_paddle" + (++seq); s.customer = customer(email); s.order = order; s.updated = nextTime();
            fsubs.put(s.id, s); return s;
        }
        static volatile long apiDelayMs = 0; // 假 API 慢多久才回（S4 的自測）
        static boolean looseStart = true;     // 啟動伺服器時放寬 POST /start 的合計限速
        static synchronized void apiHandle(com.sun.net.httpserver.HttpExchange ex) throws java.io.IOException {
            if (apiDelayMs > 0) try { Thread.sleep(apiDelayMs); } catch (InterruptedException e) { /* 照常回答 */ }
            apiCalls++;
            String path = ex.getRequestURI().getPath(), raw = ex.getRequestURI().getRawQuery();
            Map<String, String> q = new HashMap<>();
            if (raw != null) for (String kv : raw.split("&")) { int i = kv.indexOf('='); if (i > 0) q.put(kv.substring(0, i), java.net.URLDecoder.decode(kv.substring(i + 1), StandardCharsets.UTF_8)); }
            int code = 200; String body;
            if (!("Bearer " + key).equals(ex.getRequestHeaders().getFirst("Authorization"))) { code = 401; body = "{\"error\":{\"code\":\"authentication_failed\"}}"; }
            else if (apiFails) { code = 500; body = "{\"error\":{\"code\":\"internal_error\"}}"; }
            else if (path.equals("/customers")) {
                StringBuilder b = new StringBuilder();
                for (var e : customers.entrySet()) if (e.getValue().equals(q.get("email"))) b.append(b.length() == 0 ? "" : ",").append("{\"id\":\"").append(e.getKey()).append("\",\"email\":\"").append(e.getValue()).append("\"}");
                body = "{\"data\":[" + b + "],\"meta\":{\"pagination\":{\"has_more\":false}}}";
            } else if (path.startsWith("/customers/")) {
                String id = path.substring("/customers/".length()), em = customers.get(id);
                if (em == null) { code = 404; body = "{\"error\":{\"code\":\"not_found\"}}"; } else body = "{\"data\":{\"id\":\"" + id + "\",\"email\":\"" + em + "\"}}";
            } else if (path.equals("/subscriptions")) {
                List<String> st = q.containsKey("status") ? List.of(q.get("status").split(",")) : null;
                StringBuilder b = new StringBuilder();
                for (FSub s : fsubs.values()) {
                    if (q.containsKey("price_id") && !s.price.equals(q.get("price_id"))) continue;
                    if (q.containsKey("customer_id") && !s.customer.equals(q.get("customer_id"))) continue;
                    if (st != null && !st.contains(s.status)) continue;
                    b.append(b.length() == 0 ? "" : ",").append(s.json());
                }
                body = "{\"data\":[" + b + "],\"meta\":{\"pagination\":{\"has_more\":false,\"next\":null}}}";
            } else { code = 404; body = "{\"error\":{\"code\":\"not_found\"}}"; }
            byte[] o = body.getBytes(StandardCharsets.UTF_8);
            ex.getResponseHeaders().add("Content-Type", "application/json");
            ex.sendResponseHeaders(code, o.length);
            try (var os = ex.getResponseBody()) { os.write(o); }
        }

        // ---------- 通知 ----------
        static String event(String id, String type, FSub s) {
            return "{\"event_id\":\"" + id + "\",\"event_type\":\"" + type + "\",\"occurred_at\":\"" + s.updated + "\",\"notification_id\":\"ntf_" + id + "\",\"data\":" + s.json() + "}";
        }
        static String sign(String body, String secret, long ts) throws Exception {
            javax.crypto.Mac mac = javax.crypto.Mac.getInstance("HmacSHA256");
            mac.init(new javax.crypto.spec.SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return "ts=" + ts + ";h1=" + HexFormat.of().formatHex(mac.doFinal((ts + ":" + body).getBytes(StandardCharsets.UTF_8)));
        }
        static HttpResponse<String> hook(String body, String sig) throws Exception {
            HttpRequest.Builder b = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + wport + "/webhooks/paddle")).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body));
            if (sig != null) b.header("Paddle-Signature", sig);
            return http.send(b.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        }
        static HttpResponse<String> send(String id, String type, FSub s) throws Exception { String b = event(id, type, s); return hook(b, sign(b, SECRET, Instant.now().getEpochSecond())); }
        static HttpResponse<String> update(String id, FSub s, String status, String sched) throws Exception { s.status = status; s.sched = sched; s.updated = nextTime(); return send(id, "subscription.updated", s); }

        // ---------- 伺服器 ----------
        static long startServer(String... extra) throws Exception {
            String java = ProcessHandle.current().info().command().orElse("java");
            List<String> cmd = new ArrayList<>(List.of(java, lsrc.toString(), "--mode", "paddle", "--port", "" + port, "--webhook-port", "" + wport, "--data", data.toString(),
                "--paddle-config", conf.toString(), "--paddle-api", "http://127.0.0.1:" + api.getAddress().getPort(), "--otp-min-gap-seconds", "0", "--otp-max-per-hour", "1000"));
            if (looseStart) cmd.addAll(List.of("--start-per-minute", "1000")); // POST /start 的合計限速放寬（S5 的自測另外用小的值）
            cmd.addAll(List.of(extra)); // 後面的參數蓋掉前面的
            ProcessBuilder pb = new ProcessBuilder(cmd);
            pb.environment().put("PADDLE_API_KEY", key); pb.environment().put("PADDLE_CLIENT_TOKEN", token); pb.environment().put("PADDLE_WEBHOOK_SECRET", SECRET);
            pb.redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.appendTo(data.resolve("server.out").toFile()));
            long t0 = System.nanoTime();
            server = pb.start();
            for (int i = 0; i < 300; i++) {
                try { if (get("/admin/state").statusCode() == 200) return (System.nanoTime() - t0) / 1_000_000; } catch (java.io.IOException e) { /* 還沒好 */ }
                if (!server.isAlive()) break;
                Thread.sleep(100);
            }
            throw new IllegalStateException("Paddle 模式的伺服器沒有啟動；看 " + data.resolve("server.out"));
        }
        /** GET /pay（F10）：default payment link 的頁面。載入 paddle.js、照環境初始化、不呼叫 Checkout.open。 */
        static void defaultPayPage(String env, String tok) throws Exception {
            boolean sb = env.equals("sandbox");
            HttpResponse<String> a = get("/pay?_ptxn=txn_01h2b0qpjc0xt8k5aw6nsdec4p"), b = get("/pay");
            String pa = a.body(), pb = b.body();
            check("[PL1] " + env + "：GET /pay?_ptxn=txn_… → 200，載入 paddle.js，用 client token 呼叫 Paddle.Initialize，沒有 Checkout.open",
                a.statusCode() == 200 && pa.contains("<script src='https://cdn.paddle.com/paddle/v2/paddle.js'></script>") && pa.contains("Paddle.Initialize({token:\"" + tok + "\"")
                && !pa.contains("Checkout.open") && pa.contains("id=st>正在開啟 Paddle 的付款視窗"), a.statusCode() + "");
            check("[IP14] " + env + "：/pay 的狀態文字有 role=status", pa.contains("<p role=status id=st>"), "");
            check("[PL1] " + env + "：/pay " + (sb ? "設成 sandbox" : "不呼叫 Paddle.Environment.set"),
                sb ? pa.contains("Paddle.Environment.set('sandbox');") : !pa.contains("Paddle.Environment.set"), "");
            check("[PL1] " + env + "：GET /pay（沒有 _ptxn）→ 200，一句話和 /subscribe 的連結，也載入 paddle.js、沒有 Checkout.open",
                b.statusCode() == 200 && pb.contains("id=no-txn") && pb.contains("href='/subscribe'") && pb.contains("paddle/v2/paddle.js") && !pb.contains("Checkout.open"), b.statusCode() + "");
            check("[PL1] " + env + "：/pay 的頁尾有三個連結", footerOk(pa, "https://qilinfish.com") && footerOk(pb, "https://qilinfish.com"), "");
            Files.writeString(data.resolve("page-pay-" + env + ".html"), pa, StandardCharsets.UTF_8);
            Files.writeString(data.resolve("page-pay-" + env + "-no-txn.html"), pb, StandardCharsets.UTF_8);
        }
        /** 用這組 key 和 token 啟動，預期伺服器拒絕啟動。回 {結束碼, 這次的輸出}。不會開任何埠（檢查在開埠之前）。 */
        static String[] startServerExpectFail(String k, String t) throws Exception {
            String jexe = ProcessHandle.current().info().command().orElse("java");
            Path out = data.resolve("server-reject.out");
            ProcessBuilder pb = new ProcessBuilder(jexe, lsrc.toString(), "--mode", "paddle", "--port", "" + port, "--webhook-port", "" + wport, "--data", data.toString(),
                "--paddle-config", conf.toString(), "--paddle-api", "http://127.0.0.1:" + api.getAddress().getPort());
            pb.environment().put("PADDLE_API_KEY", k); pb.environment().put("PADDLE_CLIENT_TOKEN", t); pb.environment().put("PADDLE_WEBHOOK_SECRET", SECRET);
            pb.redirectErrorStream(true).redirectOutput(out.toFile());
            Process p = pb.start();
            if (!p.waitFor(30, java.util.concurrent.TimeUnit.SECONDS)) { p.destroyForcibly(); p.waitFor(); return new String[]{"timeout", ""}; }
            // 伺服器的錯誤訊息印在 stderr，用系統的編碼（Windows 中文版是 cp950）
            return new String[]{"" + p.exitValue(), new String(Files.readAllBytes(out), java.nio.charset.Charset.forName(System.getProperty("native.encoding", "UTF-8")))};
        }
        static void stopServer() throws Exception { if (server != null && server.isAlive()) { server.destroyForcibly(); server.waitFor(); } server = null; }

        // ---------- 讀伺服器狀態 ----------
        /** /admin/state 裡 Paddle 訂閱編號是 pid 的那一份：{我方編號, email, 授權碼, 狀態, 排定的變更}；沒有回 null。 */
        static String[] local(String pid) throws Exception {
            Matcher m = Pattern.compile("\\{\"id\":\"(sub_[a-z0-9]+)\",\"email\":\"([^\"]*)\",\"code\":\"([^\"]*)\",\"status\":\"([^\"]*)\"[^{}]*\"paddle_subscription\":\"" + Pattern.quote(pid) + "\"[^{}]*\"scheduled_change\":(null|\"[^\"]*\")").matcher(get("/admin/state").body());
            return m.find() ? new String[]{m.group(1), m.group(2), m.group(3), m.group(4), m.group(5)} : null;
        }
        static int counter(String k) throws Exception { Matcher m = Pattern.compile("\"" + k + "\":(\\d+)").matcher(get("/admin/state").body()); return m.find() ? Integer.parseInt(m.group(1)) : 0; }
        /** S6 之後紀錄分成 server.log 和 requests.log；這裡的檢查不管在哪一個檔，兩個都讀（分檔另外在 --limits 測）。 */
        static String serverLog() throws Exception { return Files.readString(data.resolve("server.log"), StandardCharsets.UTF_8) + (Files.exists(data.resolve("requests.log")) ? Files.readString(data.resolve("requests.log"), StandardCharsets.UTF_8) : ""); }
        /** 訂閱頁填 email → 付款頁。回 {HTTP 狀態, 頁面, 完成頁 token, 結帳編號}。 */
        static String[] checkout(String email) throws Exception {
            HttpResponse<String> r = form("/start", "email=" + URLEncoder.encode(email, StandardCharsets.UTF_8));
            Matcher t = Pattern.compile("location.href='/thanks\\?t='\\+\"([A-Za-z0-9_-]+)\"").matcher(r.body()), o = Pattern.compile("customData:\\{order:\"(ord_[a-z0-9]+)\"\\}").matcher(r.body());
            return new String[]{"" + r.statusCode(), r.body(), t.find() ? t.group(1) : null, o.find() ? o.group(1) : null};
        }
        /** 英文的填 email 頁 → 付款頁。回 {HTTP 狀態, 頁面, 完成頁 token, 結帳編號}。經過連結檢查。 */
        static String[] checkoutEn(String email) throws Exception {
            HttpResponse<String> r = enForm("/en/start", "email=" + URLEncoder.encode(email, StandardCharsets.UTF_8));
            Matcher t = Pattern.compile("location.href='/en/thanks\\?t='\\+\"([A-Za-z0-9_-]+)\"").matcher(r.body()), o = Pattern.compile("customData:\\{order:\"(ord_[a-z0-9]+)\"\\}").matcher(r.body());
            return new String[]{"" + r.statusCode(), r.body(), t.find() ? t.group(1) : null, o.find() ? o.group(1) : null};
        }
        /** subscription-english SE2：Paddle 模式（sandbox、假的 API）的英文頁和 locale。每一個英文回應都經過連結檢查。 */
        static void englishPaddle(String ts) throws Exception {
            String T = "[SE2] ";
            String ce = enGet("/en/checkout").body();
            check(T + "/en/checkout：英文的 email 表單送到 /en/start，sandbox 的說明是英文", ce.startsWith("<!doctype html><html lang=en>") && ce.contains("<form method=post action=/en/start>")
                && ce.contains("id=sandbox-note> (Paddle sandbox; test cards are not charged)<") && ce.contains("id=next>Next: payment<") && footerOkEn(ce, "https://qilinfish.com"), "");
            expect(T + "POST /en/start email 格式不對 → 400 英文", enForm("/en/start", "email=abc"), 400, "id=error>Enter a valid email address, for example name@example.com.<");
            apiFails = true;
            HttpResponse<String> r = enForm("/en/start", "email=" + URLEncoder.encode("se2+fail" + ts + "@example.com", StandardCharsets.UTF_8));
            apiFails = false;
            check(T + "向 Paddle 查詢失敗 → 503 英文，不開結帳", r.statusCode() == 503 && r.body().contains("Try again later.") && !r.body().contains("Paddle.Checkout.open"), r.statusCode() + "");
            String emailN = "se2+n" + ts + "@example.com";
            String[] co = checkoutEn(emailN);
            check(T + "英文付款頁：Checkout.open 的 settings 有 locale:'en'，付款後跳到 /en/thanks，狀態文字是英文", co[0].equals("200") && co[1].contains("settings:{displayMode:'overlay',allowLogout:false,locale:'en'}")
                && co[2] != null && co[1].contains("textContent='Payment sent. Opening the confirmation page…'") && co[1].contains("id=st>Opening Paddle checkout…<") && co[1].contains("Paddle.Environment.set('sandbox');"), co[0]);
            String[] coZh = checkout("se2+zh" + ts + "@example.com");
            check(T + "中文付款頁：Checkout.open 的 settings 有 locale:'zh-TW'，付款後跳到 /thanks", coZh[0].equals("200") && coZh[1].contains("settings:{displayMode:'overlay',allowLogout:false,locale:'zh-TW'}") && coZh[2] != null, coZh[0]);
            Files.writeString(data.resolve("page-pay-en.html"), co[1], StandardCharsets.UTF_8);
            Files.writeString(data.resolve("page-pay-zh.html"), coZh[1], StandardCharsets.UTF_8);
            HttpResponse<String> conf = enGet("/en/thanks?t=" + co[2]);
            check(T + "/en/thanks（確認中）：英文，沒有 JavaScript 時每 2 秒重新整理", conf.statusCode() == 200 && conf.body().contains("<h1 id=confirming>Confirming payment</h1>") && conf.body().contains("<noscript><meta http-equiv=refresh content=2></noscript>"), conf.statusCode() + "");
            FSub sn = fsub(emailN, co[3]);
            send("evt_selftest_en1", "subscription.created", sn);
            String thEn = enGet("/en/thanks?t=" + co[2]).body();
            check(T + "/en/thanks（付款完成）：英文，授權碼和下載", thEn.contains("<h1 class=ok>Payment complete</h1>") && codeOn(thEn) != null && thEn.contains("id=download"), "");
            String pm = get("/admin/outbox/latest?kind=code").body();
            check("[SE4] Paddle 模式（通知觸發）的授權碼信是英文，說明頁連到 /en/download/help", pm.contains("To: " + emailN + "\nSubject: Your Trunifact license code\n") && pm.contains("License code: " + codeOn(thEn))
                && pm.contains(base + "/en/download/help") && !CJK.matcher(pm).find(), pm.split("\n")[0]);
            List<String> bad = new ArrayList<>();
            for (String[] fc : new String[][]{{"subscriptions.tsv", "16"}, {"orders.tsv", "5"}})
                for (String l : Files.readAllLines(data.resolve(fc[0]), StandardCharsets.UTF_8)) if (!l.isBlank() && l.split("\t", -1).length != Integer.parseInt(fc[1])) bad.add(fc[0] + ":" + l.split("\t")[0]);
            check("[SE4] Paddle 模式的資料檔欄數不變：subscriptions.tsv 16 欄、orders.tsv 5 欄（不存語言，D8）", bad.isEmpty(), String.join(",", bad));
            String[] dup = checkoutEn(emailN);
            check(T + "已有有效訂閱的 email → 409 英文「This email already has a subscription」，連到 /en/checkout（S3）", dup[0].equals("409") && dup[1].contains("<h1 class=bad id=blocked>This email already has a subscription</h1>")
                && dup[1].contains("We sent the details to this email address.") && dup[1].contains("href='/en/checkout'") && !dup[1].contains("Paddle.Checkout.open"), dup[0]);
            String emailP = "se2+p" + ts + "@example.com";
            FSub sp = fsub(emailP, null); sp.status = "past_due";
            String[] pd = checkoutEn(emailP);
            check(T + "扣款失敗的 email → 同樣的 409 英文頁（換掉 email 後逐字相同），不提扣款（S3）", pd[0].equals("409") && pd[1].replace(emailP, "X").equals(dup[1].replace(emailN, "X")) && !pd[1].contains("payment"), pd[0]);
            Files.writeString(data.resolve("page-blocked-en.html"), dup[1], StandardCharsets.UTF_8);
            fsubs.remove(sp.id);
            update("evt_selftest_en2", sn, "canceled", null);
            HttpResponse<String> cs = enGet("/en/thanks?t=" + co[2]);
            check(T + "/en/thanks（訂閱已取消）：英文的狀態頁，不顯示授權碼", cs.body().contains("<h1 class=bad id=sub-status>This subscription is cancelled</h1>") && codeOn(cs.body()) == null, "");
            expect(T + "/en/thanks 錯的 token → 404 英文", enGet("/en/thanks?t=" + b64u(new byte[24])), 404, "Subscription not found");
            HttpResponse<String> a = enGet("/en/pay?_ptxn=txn_01h2b0qpjc0xt8k5aw6nsdec4p"), b = enGet("/en/pay");
            check(T + "/en/pay?_ptxn=…：Paddle.Initialize 的 checkout.settings 有 locale:'en'，沒有 Checkout.open，文字是英文", a.statusCode() == 200
                && a.body().contains("checkout:{settings:{displayMode:'overlay',allowLogout:false,locale:'en'}}") && !a.body().contains("Checkout.open") && a.body().contains("id=st>Opening the Paddle payment window…<"), a.statusCode() + "");
            check(T + "/pay?_ptxn=…（中文）：Paddle.Initialize 的 checkout.settings 有 locale:'zh-TW'", get("/pay?_ptxn=txn_01h2b0qpjc0xt8k5aw6nsdec4p").body().contains("checkout:{settings:{displayMode:'overlay',allowLogout:false,locale:'zh-TW'}}"), "");
            check(T + "/en/pay（沒有 _ptxn）：英文，連到 /en/subscribe", b.statusCode() == 200 && b.body().contains("id=no-txn>") && b.body().contains("href='/en/subscribe'"), b.statusCode() + "");
            Files.writeString(data.resolve("page-default-pay-en.html"), a.body(), StandardCharsets.UTF_8);
            HttpResponse<String> bill = enGet("/en/billing");
            check(T + "Paddle 模式 GET /en/billing → 302 到 customer portal", bill.statusCode() == 302 && bill.headers().firstValue("Location").orElse("").equals(PORTAL), bill.statusCode() + "");
            expect(T + "Paddle 模式 POST /en/pay → 404 英文", enForm("/en/pay", "email=a%40example.com"), 404, "Page not found");
            // ---- SE3：Paddle 模式的切換連結 ----
            check("[SE3] Paddle 模式：付款頁、擋住頁（表單送出才到）連到另一個語言的 /checkout", switchIs(co[1], "/checkout", "中文") && switchIs(coZh[1], "/en/checkout", "English") && switchIs(dup[1], "/checkout", "中文"), "");
            check("[SE3] Paddle 模式：/en/pay?_ptxn=… 連到 /pay?_ptxn=…（保留查詢字串），/en/checkout 連到 /checkout", switchIs(a.body(), "/pay?_ptxn=txn_01h2b0qpjc0xt8k5aw6nsdec4p", "中文") && switchIs(ce, "/checkout", "中文")
                && switchIs(get("/pay?_ptxn=txn_01h2b0qpjc0xt8k5aw6nsdec4p").body(), "/en/pay?_ptxn=txn_01h2b0qpjc0xt8k5aw6nsdec4p", "English"), "");
            check("[SE3] Paddle 模式：完成頁（確認中、已取消）的切換連結保留 token", switchIs(cs.body(), "/thanks?t=" + co[2], "中文") && switchIs(get("/thanks?t=" + co[2]).body(), "/en/thanks?t=" + co[2], "English"), "");
            enGet("/en/subscribe");
            crawl("/en/", "/en/download/help");
            linkReport(T);
        }
        /** outbox 裡寄給 email 的最新一封「已經有訂閱」信（S3）；沒有回 null。 */
        static String alreadyMail(String email) throws Exception {
            try (var st = Files.list(data.resolve("outbox"))) {
                for (Path f : st.filter(x -> x.getFileName().toString().endsWith("-already.txt")).sorted(Comparator.reverseOrder()).toList()) {
                    String m = Files.readString(f, StandardCharsets.UTF_8);
                    if (m.startsWith("To: " + email + "\n")) return m;
                }
            }
            return null;
        }
        static long alreadyMails(String email) throws Exception {
            try (var st = Files.list(data.resolve("outbox"))) {
                long n = 0;
                for (Path f : st.filter(x -> x.getFileName().toString().endsWith("-already.txt")).toList()) if (Files.readString(f, StandardCharsets.UTF_8).startsWith("To: " + email + "\n")) n++;
                return n;
            }
        }
        /** S3：「已經有訂閱」的信，每個 email 間隔和每小時次數照驗證碼的設定。這裡用 1 秒、一小時 3 封重啟，頁面每次都一樣。 */
        static void alreadyMailLimit(String ts) throws Exception {
            stopServer();
            startServer("--otp-min-gap-seconds", "1", "--otp-max-per-hour", "3");
            String e = "s3+limit" + ts + "@example.com";
            fsub(e, null); // 在 Paddle 有一份有效訂閱
            List<String> got = new ArrayList<>(); Set<String> pages = new HashSet<>();
            for (int k = 0; k < 5; k++) {
                if (k >= 2) Thread.sleep(1200);
                long n0 = alreadyMails(e);
                String[] r = checkout(e);
                pages.add(r[0] + r[1]);
                got.add(r[0] + (alreadyMails(e) > n0 ? "+信" : ""));
            }
            System.out.println("      同一個 email 送 5 次（第 2 次馬上送，之後每次隔 1.2 秒）：" + got);
            check("[S3] 「已經有訂閱」的信：間隔內不再寄、一小時第 4 次起不寄（這次 1 秒、3 封）；每次都是同一個 409 頁", got.equals(List.of("409+信", "409", "409+信", "409+信", "409")) && pages.size() == 1, got.toString());
            check("[S3] 沒寄的那幾次紀錄寫 ALREADY-MAIL throttled，不寫 email", serverLog().contains("ALREADY-MAIL throttled\n") , "");
        }
        static HttpResponse<String> startFrom(String ip, String email) throws Exception {
            HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(base + "/start")).header("Content-Type", "application/x-www-form-urlencoded");
            if (ip != null) b.header("CF-Connecting-IP", ip);
            return http.send(b.POST(HttpRequest.BodyPublishers.ofString("email=" + URLEncoder.encode(email, StandardCharsets.UTF_8))).build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        }
        /** 資料夾裡（含紀錄、server.out、outbox）有出現任何一個字串的檔名。 */
        static List<String> filesWith(String... needles) throws Exception {
            List<String> hold = new ArrayList<>();
            try (var st = Files.walk(data)) {
                for (Path f : st.filter(Files::isRegularFile).toList()) {
                    String c = new String(Files.readAllBytes(f), StandardCharsets.UTF_8);
                    for (String n : needles) if (c.contains(n)) { hold.add(data.relativize(f) + "（" + n + "）"); break; }
                }
            }
            return hold;
        }
        static int stateNum(String k) throws Exception { Matcher m = Pattern.compile("\"" + k + "\":(\\d+)").matcher(get("/admin/state").body()); return m.find() ? Integer.parseInt(m.group(1)) : -1; }
        /** S5：付款了才存、完成頁 token、不用 email 猜、POST /start 的限速、記憶體裡的 IP 定時清。 */
        static void payThenStore(String ts) throws Exception {
            String T = "[S5] ";
            stopServer();
            startServer("--start-per-source", "5", "--start-per-minute", "8");
            String unpaid = "s5+unpaid" + ts + "@example.com";
            String[] u = checkout(unpaid);
            Path ot = data.resolve("orders.tsv");
            String otsv = Files.exists(ot) ? Files.readString(ot, StandardCharsets.UTF_8) : "", stt = get("/admin/state").body();
            check(T + "付款前不存結帳：orders.tsv 和 /admin/state 都沒有這一筆", u[0].equals("200") && u[3] != null && !otsv.contains(u[3]) && !stt.contains(u[3]) && !stt.contains(unpaid), u[0]);
            List<String> hold = filesWith(unpaid, URLEncoder.encode(unpaid, StandardCharsets.UTF_8));
            check(T + "沒付款的 email 沒有出現在資料夾的任何檔案（紀錄、server.out、outbox 都沒有）", hold.isEmpty(), hold.toString());
            check(T + "紀錄的 PRECHECK、CHECKOUT 行和查 Paddle 的網址不寫 email", serverLog().contains("PRECHECK -> none ") && serverLog().contains("CHECKOUT " + u[3]) && serverLog().contains("/customers?email=… -> 200"), "");
            HttpResponse<String> c = get("/thanks?t=" + u[2]);
            check(T + "還沒付款時，完成頁顯示「正在確認付款」，不寫 email", c.statusCode() == 200 && c.body().contains("id=confirming") && !c.body().contains(unpaid) && c.body().contains("授權碼會寄到你付款時填的 email"), brief(c));
            String flipped = u[2].substring(0, u[2].length() - 1) + (u[2].endsWith("A") ? "B" : "A");
            check(T + "簽章改了一個字的 token → 404", get("/thanks?t=" + flipped).statusCode() == 404, "");
            check(T + "別的結帳編號配這個簽章 → 404", get("/thanks?t=ord_" + "a".repeat(20) + u[2].substring(24)).statusCode() == 404, "");
            String guess = "s5+guess" + ts + "@example.com";
            String[] g = checkout(guess);
            FSub gs = fsub(guess, null);
            send("evt_selftest_s5guess", "subscription.created", gs);
            check(T + "付款通知沒有帶結帳編號時，不用 email 猜：這個 email 的完成頁還在確認，授權碼信照樣寄出", get("/thanks?t=" + g[2]).body().contains("id=confirming") && local(gs.id) != null
                && get("/admin/outbox/latest?kind=code").body().contains("To: " + guess), "");

            // ---- 限速：同一個來源每分鐘 5 次，合計每分鐘 8 次（這次的值；預設 60） ----
            List<Integer> a = new ArrayList<>();
            for (int k = 0; k < 5; k++) a.add(startFrom("198.51.100.7", "s5+a" + k + ts + "@example.com").statusCode());
            HttpResponse<String> a6 = startFrom("198.51.100.7", "s5+a6" + ts + "@example.com");
            HttpResponse<String> b1 = startFrom("203.0.113.5", "s5+b" + ts + "@example.com");
            HttpResponse<String> n1 = startFrom(null, "s5+n" + ts + "@example.com"), c1 = startFrom("192.0.2.33", "s5+c" + ts + "@example.com");
            System.out.println("      來源 A 5 次：" + a + "，A 第 6 次：" + a6.statusCode() + " Retry-After " + a6.headers().firstValue("Retry-After").orElse("-") + "，B：" + b1.statusCode() + "，沒有來源：" + n1.statusCode() + "，C：" + c1.statusCode());
            check(T + "同一個來源一分鐘內第 6 次 → 429，有 Retry-After，頁面不寫 email", a.equals(List.of(200, 200, 200, 200, 200)) && a6.statusCode() == 429 && a6.headers().firstValue("Retry-After").isPresent()
                && a6.body().contains("現在送出的次數太多，請 ") && !a6.body().contains("s5+a6"), a + " " + a6.statusCode());
            check(T + "另一個來源不受影響 → 200（被來源擋下的那次不算進合計）", b1.statusCode() == 200, brief(b1));
            check(T + "合計滿 8 次之後，沒有來源的請求和新的來源 → 429", n1.statusCode() == 429 && c1.statusCode() == 429 && n1.body().contains("秒後再試"), n1.statusCode() + "/" + c1.statusCode());
            check(T + "紀錄寫 START-THROTTLED source、total", serverLog().contains("START-THROTTLED source retry_after=") && serverLog().contains("START-THROTTLED total retry_after="), "");
            check(T + "記憶體裡記著 2 個來源（/admin/state 只給數字）", stateNum("start_sources") == 2, stateNum("start_sources") + "");
            List<String> ips = filesWith("198.51.100.7", "203.0.113.5", "192.0.2.33");
            check(T + "來源 IP 沒有寫進資料夾的任何檔案（紀錄、server.out）", ips.isEmpty(), ips.toString());

            // ---- 重啟（預設的限速、視窗改成 2 秒）：完成頁 token 照樣有效；付款通知到了才存；IP 每 10 秒定時清 ----
            stopServer();
            looseStart = false;
            startServer("--start-window-seconds", "2");
            looseStart = true;
            check(T + "沒有給參數時，限速是合計每分鐘 60 次、每個來源 5 次（紀錄的 PADDLE 行）", serverLog().contains("start-limit=60pm/5ps window=2s"), "");
            check(T + "伺服器重啟後，付款前的完成頁 token 照樣有效（正在確認付款）", get("/thanks?t=" + u[2]).body().contains("id=confirming"), "");
            FSub us = fsub(unpaid, u[3]);
            send("evt_selftest_s5paid", "subscription.created", us);
            String th = get("/thanks?t=" + u[2]).body();
            check(T + "付款通知到了 → 同一個網址顯示授權碼；這時才存這一筆（orders.tsv 有結帳編號和 email）", codeOn(th) != null && codeOn(th).equals(local(us.id)[2])
                && Files.readString(ot, StandardCharsets.UTF_8).contains(u[3] + "\t" + u[2] + "\t" + unpaid + "\t"), "");
            HttpResponse<String> d1 = startFrom("192.0.2.99", "s5+d" + ts + "@example.com");
            long t0 = System.currentTimeMillis(), gone = -1;
            int n0 = stateNum("start_sources");
            while (System.currentTimeMillis() - t0 < 20_000) { if (stateNum("start_sources") == 0) { gone = System.currentTimeMillis() - t0; break; } Thread.sleep(250); }
            System.out.println("      來源 IP 記了 " + n0 + " 個，" + gone + " 毫秒後被定時清掉（視窗 2 秒，每 10 秒清一次；這段時間沒有別的 POST /start）");
            check(T + "記憶體裡的來源 IP 由每 10 秒的定時清除清掉，不等下一個請求（這次 2–12.5 秒）", d1.statusCode() == 200 && n0 == 1 && gone >= 1500 && gone <= 12_500, gone + " 毫秒");
        }
        /** blocking-fixes BF8–BF12（訂閱伺服器的部分）。 */
        static void blockingFixes(String ts) throws Exception {
            stopServer();
            startServer();
            serverErrors(ts);
            payNotOpened(ts);
            nextSteps(ts);
            startForm(ts);
            confirming(ts);
        }
        /** BF12：確認付款頁在背景每 2 秒問 /thanks/status，60 秒後多一段說明；整頁重新整理只在沒有 JavaScript 時。計時在瀏覽器裡的行為不在自測裡測。 */
        static void confirming(String ts) throws Exception {
            String T = "[BF12] ", email = "bf12" + ts + "@example.com";
            String[] co = checkout(email);
            String zh = get("/thanks?t=" + co[2]).body(), en = enGet("/en/thanks?t=" + co[2]).body();
            check(T + "每 2 秒問 /thanks/status（中文頁問 /thanks/status，英文頁問 /en/thanks/status），沒有別的間隔", zh.contains("setInterval(function(){fetch('/thanks/status?t='+\"" + co[2] + "\")") && en.contains("setInterval(function(){fetch('/en/thanks/status?t='+\"" + co[2] + "\")")
                && zh.contains("},2000);})();</script>") && zh.split("setInterval\\(", -1).length == 2 && zh.split("http-equiv=refresh", -1).length == 2, "");
            check(T + "60 秒後的說明是規格的文字（中、英）", zh.contains("p.textContent='付款確認比平常久。這一頁會繼續確認。如果你已經付款，不用再付一次：確認之後，授權碼會寄到付款時填的 email。沒收到的話，先看垃圾郵件匣。'") && zh.contains("},60000);")
                && en.contains("p.textContent='The payment confirmation is taking longer than usual. This page keeps checking. If you have paid, do not pay again: after the confirmation, we send your license code to the email you used to pay. If you do not see it, check your spam folder.'"), "");
            check(T + "頁面寫「每 2 秒自動確認一次」，不寫重新整理（中、英；F19）", zh.contains("<p class=meta>這一頁每 2 秒自動確認一次。也可以關掉這一頁，授權碼會寄到你付款時填的 email。</p>") && !zh.contains("自動重新整理")
                && en.contains("<p class=meta>This page checks every 2 seconds. You can also close it; we send the license code to the email you used to pay.</p>") && !en.contains("reloads every"), "");
            HttpResponse<String> s0 = enGet("/en/thanks/status?t=" + co[2]);
            send("evt_selftest_bf12" + ts, "subscription.created", fsub(email, co[3]));
            HttpResponse<String> s1 = enGet("/en/thanks/status?t=" + co[2]);
            check(T + "/en/thanks/status：付款通知到之前 confirming，之後 active；這時的完成頁沒有查詢的 script", s0.body().equals("{\"state\":\"confirming\"}") && s1.body().equals("{\"state\":\"active\"}")
                && !get("/thanks?t=" + co[2]).body().contains("setInterval"), s0.body() + " → " + s1.body());
        }
        /** BF11：email 填錯時錯誤在欄位下面並和欄位綁定；送出後停用按鈕的 script。429 照舊清空欄位（[S5] 那一項）。 */
        static void startForm(String ts) throws Exception {
            String T = "[BF11] ";
            for (boolean en : new boolean[]{false, true}) {
                String p = en ? "/en" : "", msg = en ? "Enter a valid email address, for example name@example.com." : "請填一個有效的 email，例如 name@example.com。", tag = en ? "（英文）" : "（中文）";
                String bad = (en ? enForm("/en/start", "email=someone%40example") : form("/start", "email=someone%40example")).body(), clean = (en ? enGet("/en/checkout") : get("/checkout")).body();
                check(T + "email 填錯：欄位有 aria-invalid、aria-describedby=error，留著填的字；錯誤只有一個，緊接在欄位下面" + tag,
                    bad.contains("<input type=email name=email id=email required aria-invalid=true aria-describedby=error value='someone@example'></label></p><p class=bad role=alert id=error>" + msg + "</p><button class=btn id=next>") && bad.split("id=error>", -1).length == 2, "");
                check(T + "還沒填錯時，欄位沒有 aria-invalid，也沒有錯誤" + tag, clean.contains("id=email required value=''") && !clean.contains("aria-invalid") && !clean.contains("id=error"), "");
                check(T + "送出後停用「下一步：付款」，30 秒後和按上一頁回來時恢復" + tag, clean.contains("b.disabled=true;") && clean.contains("b.textContent='" + (en ? "Checking…" : "正在確認…") + "'") && clean.contains("setTimeout(back,30000)")
                    && clean.contains("addEventListener('pageshow',back)") && bad.contains("setTimeout(back,30000)"), "");
            }
            apiFails = true;
            String fail = form("/start", "email=bf11" + ts + "%40example.com").body();
            apiFails = false;
            check(T + "查詢失敗（503）不是 email 填錯：欄位沒有 aria-invalid，email 留著", !fail.contains("aria-invalid") && fail.contains("value='bf11" + ts + "@example.com'") && fail.contains("id=error>現在無法"), "");
        }
        /** BF10：錯誤頁有下一步的連結；PORTAL_URL 有填才有「更新付款方式」；對不到訂閱時不寫「授權碼也寄到你的 email 了」。 */
        static void nextSteps(String ts) throws Exception {
            String T = "[BF10] ";
            Map<String, String> tok = new LinkedHashMap<>(); // 狀態 → 完成頁 token
            for (String st : List.of("past_due", "paused", "trialing", "canceled")) {
                String email = "bf10" + st + ts + "@example.com";
                String[] co = checkout(email);
                FSub s = fsub(email, co[3]);
                send("evt_selftest_bf10" + st + ts, "subscription.created", s);
                update("evt_selftest_bf10u" + st + ts, s, st, null);
                tok.put(st, co[2]);
            }
            for (boolean portal : new boolean[]{true, false}) {
                if (!portal) { // PORTAL_URL 是空的（正式環境有第一位買家之前就是這樣）
                    stopServer();
                    Files.writeString(conf, "PRICE_ID=" + PRICE + "\nNTFSET_ID=ntfset_selftest\nPORTAL_URL=\n");
                    startServer();
                }
                List<String> bad = new ArrayList<>();
                for (String st : List.of("past_due", "paused", "trialing")) {
                    String zh = get("/thanks?t=" + tok.get(st)).body(), en = enGet("/en/thanks?t=" + tok.get(st)).body();
                    boolean btn = zh.contains("<a class=btn id=update-payment href='/billing'>更新付款方式</a>") && en.contains("<a class=btn id=update-payment href='/en/billing'>Update payment method</a>");
                    boolean none = !zh.contains("更新付款方式") && !zh.contains("/billing") && !en.contains("Update payment method") && !en.contains("/billing");
                    if (!(portal ? btn : none) || !zh.contains("id=sub-status") || zh.contains("id=resubscribe") || codeOn(zh) != null) bad.add(st);
                }
                check(T + "PORTAL_URL " + (portal ? "有填：扣款失敗、暫停、試用的頁面有「更新付款方式」，連到 /billing" : "沒填：扣款失敗、暫停、試用的頁面沒有按鈕，也沒有 /billing 的連結") + "（中、英）", bad.isEmpty(), bad.toString());
                String zh = get("/thanks?t=" + tok.get("canceled")).body(), en = enGet("/en/thanks?t=" + tok.get("canceled")).body();
                check(T + "PORTAL_URL " + (portal ? "有填" : "沒填") + "：已取消的頁面有「重新訂閱」，沒有「更新付款方式」（中、英）", zh.contains("<a class=btn id=resubscribe href='/subscribe'>重新訂閱</a>") && en.contains("<a class=btn id=resubscribe href='/en/subscribe'>Subscribe again</a>")
                    && !zh.contains("id=update-payment") && !en.contains("id=update-payment"), "");
            }
            String backZh = "<a href='/subscribe'>回訂閱頁</a>", backEn = "<a href='/en/subscribe'>Back to the subscription page</a>";
            HttpResponse<String> b = get("/billing"), be = enGet("/en/billing");
            check(T + "PORTAL_URL 沒填：/billing → 503，有回訂閱頁的連結（中、英）", b.statusCode() == 503 && b.body().contains(backZh) && be.statusCode() == 503 && be.body().contains(backEn), b.statusCode() + "");
            HttpResponse<String> n = get("/thanks?t=nope"), ne = enGet("/en/thanks?t=nope");
            check(T + "對不到訂閱（Paddle 模式）→ 404，規格的句子和回訂閱頁的連結（中、英）", n.statusCode() == 404 && ne.statusCode() == 404 && noSubOk(n.body(), ne.body()), brief(n));
            Path dl = data.resolve("downloads"), dlKeep = data.resolve("downloads-keep"); // 前面的自測放了安裝檔：先移開
            Files.move(dl, dlKeep);
            HttpResponse<String> d, de;
            try { d = get("/download"); de = enGet("/en/download"); } finally { Files.move(dlKeep, dl); }
            HttpResponse<String> f = get("/download/Trunifact-9.exe"), fe = enGet("/en/download/Trunifact-9.exe");
            check(T + "還沒有安裝檔 → 404，有回訂閱頁的連結（中、英）", d.statusCode() == 404 && d.body().contains(backZh) && de.statusCode() == 404 && de.body().contains(backEn), d.statusCode() + "");
            check(T + "沒有這個安裝檔 → 404，有回說明頁的連結（中、英）", f.statusCode() == 404 && f.body().contains("<a href='/download/help'>回說明頁</a>") && fe.statusCode() == 404 && fe.body().contains("<a href='/en/download/help'>Back to the help page</a>"), f.statusCode() + "");
            stopServer();
            Files.writeString(conf, "PRICE_ID=" + PRICE + "\nNTFSET_ID=ntfset_selftest\nPORTAL_URL=" + PORTAL + "\n");
            startServer();
        }
        /** BF9：付款頁和 /pay 有 20 秒的檢查、說明、「再試一次」和沒有 JavaScript 的說明；不關 Paddle 的遮罩。瀏覽器裡的行為不在自測裡測。 */
        static void payNotOpened(String ts) throws Exception {
            String T = "[BF9] ", q = "?_ptxn=txn_01h2b0qpjc0xt8k5aw6nsdec4p";
            String zhMsg = "Paddle 結帳還沒有開啟。可以再等一下；也可以檢查網路連線、暫停擋廣告的外掛，然後按「再試一次」。";
            String enMsg = "Paddle checkout has not opened yet. You can wait a little longer. You can also check your internet connection, pause your ad blocker, and then select \\u0022Try again\\u0022.";
            String[][] pages = {{"付款頁", checkout("bf9" + ts + "@example.com")[1], checkoutEn("bf9en" + ts + "@example.com")[1], "再<a href='/checkout'>回上一步</a>。", "then <a href='/en/checkout'>go back one step</a>."},
                {"/pay", get("/pay" + q).body(), enGet("/en/pay" + q).body(), "再重新整理這一頁。", "then reload this page."}};
            for (String[] p : pages) {
                String zh = p[1], en = p[2];
                check(T + p[0] + "：20 秒的說明和「再試一次」（中、英）", zh.contains(zhMsg) && en.contains(enMsg) && zh.contains("setTimeout(payFail,20000)") && en.contains("setTimeout(payFail,20000)")
                    && zh.contains("onclick='payRetry()'>再試一次</button>") && en.contains("onclick='payRetry()'>Try again</button>"), "");
                check(T + p[0] + "：檢查放在 Paddle.js 前面；看 checkout.loaded 和 checkout.error；不呼叫 Checkout.close()", zh.contains("payWait();</script><script src='https://cdn.paddle.com/paddle/v2/paddle.js'></script><script>payReady();</script>")
                    && zh.contains("n==='checkout.loaded'") && zh.contains("n==='checkout.error'") && zh.contains("payEvent(e.name)") && !zh.contains("Checkout.close"), "");
                check(T + p[0] + "：沒有 JavaScript 的說明（中、英）", zh.contains("id=no-js>開啟 Paddle 的付款視窗需要 JavaScript。請在瀏覽器開啟 JavaScript，" + p[3] + "</p></noscript>")
                    && en.contains("id=no-js>The Paddle payment window needs JavaScript. Turn on JavaScript in your browser, " + p[4] + "</p></noscript>"), "");
            }
            check(T + "付款頁：每次 Checkout.open 之前重新計時", pages[0][1].contains("function openCo(){payInit();payWait();") && pages[0][1].split("Paddle\\.Checkout\\.open\\(", -1).length == 2, "");
            check(T + "付款頁：「再試一次」用不同的網址重新載入 Paddle.js；Initialize 一頁只呼叫一次", pages[0][1].contains("x.src='https://cdn.paddle.com/paddle/v2/paddle.js?retry='+Date.now();") && pages[0][1].contains("function payInit(){if(payP)return;payP=window.Paddle;")
                && pages[0][1].contains("function payReady(){if(payP){window.Paddle=payP;return;}") && pages[0][1].split("Paddle\\.Initialize\\(", -1).length == 2, "");
            String none = get("/pay").body();
            check(T + "/pay 沒有 _ptxn：沒有「再試一次」，也沒有 JavaScript 的說明", !none.contains("id=retry") && !none.contains("id=no-js"), "");
        }
        /** BF8：伺服器出錯（這裡把 outbox 換成一個檔，寄信寫檔失敗）時，頁面和 /api/ 都不寫例外和路徑；例外只在紀錄。 */
        static void serverErrors(String ts) throws Exception {
            String T = "[BF8] ", email = "bf8" + ts + "@example.com";
            send("evt_selftest_bf8" + ts, "subscription.created", fsub(email, null));
            Path ob = data.resolve("outbox"), keep = data.resolve("outbox-keep");
            Files.move(ob, keep); Files.writeString(ob, "x");
            HttpResponse<String> zh, en, apiR;
            try {
                zh = form("/start", "email=" + URLEncoder.encode(email, StandardCharsets.UTF_8));
                en = enForm("/en/start", "email=" + URLEncoder.encode(email, StandardCharsets.UTF_8));
                apiR = start(email);
            } finally { Files.delete(ob); Files.move(keep, ob); }
            Pattern leak = Pattern.compile("Exception|outbox|java\\.|" + Pattern.quote(data.getFileName().toString()));
            check(T + "伺服器出錯的頁面（中文）：500、HTML、規格的文字、回 /subscribe 的連結，沒有例外和路徑", zh.statusCode() == 500 && zh.headers().firstValue("Content-Type").orElse("").startsWith("text/html")
                && zh.body().contains("<h1 class=bad>伺服器錯誤</h1><p>我們的伺服器出了問題，這一頁沒有完成。請稍後再試。</p>") && zh.body().contains("<a href='/subscribe'>回訂閱頁</a>") && !leak.matcher(zh.body()).find(), brief(zh));
            check(T + "伺服器出錯的頁面（英文）：同上，連到 /en/subscribe", en.statusCode() == 500 && en.body().startsWith("<!doctype html><html lang=en>")
                && en.body().contains("<h1 class=bad>Server error</h1><p>Something went wrong on our server, and this page did not finish. Try again later.</p>") && en.body().contains("<a href='/en/subscribe'>Back to the subscription page</a>") && !leak.matcher(en.body()).find(), brief(en));
            expectErr(T + "/api/ 出錯 → 500 {\"error\":\"server-error\"}，沒有例外", apiR, 500, "server-error");
            check(T + "例外照舊寫在紀錄的 ERR 行（三次）", serverLog().lines().filter(l -> l.contains(" ERR ") && l.contains("Exception") && l.contains("outbox")).count() == 3, "");
        }
        static String codeOn(String page) { Matcher m = Pattern.compile("id=license-code>([A-Z0-9-]+)<").matcher(page); return m.find() ? m.group(1) : null; }
        static String otpFor(String email) throws Exception { start(email); return otpFromMail(); }

        static void run(int p, Path dataDir) throws Exception {
            if (p == 0) throw new IllegalArgumentException("Paddle 自測要 --port");
            port = p; wport = p + 1; base = "http://127.0.0.1:" + port; adminBase = "http://127.0.0.1:" + (port + 2);
            data = dataDir.toAbsolutePath(); Files.createDirectories(data);
            lsrc = Paths.get(System.getProperty("jdk.launcher.sourcefile", "SelfTest.java")).toAbsolutePath().getParent().resolve("LicenseServer.java");
            conf = data.resolve("paddle-selftest.conf");
            Files.writeString(conf, "PRICE_ID=" + PRICE + "\nNTFSET_ID=ntfset_selftest\nPORTAL_URL=" + PORTAL + "\n");
            api = com.sun.net.httpserver.HttpServer.create(new java.net.InetSocketAddress("127.0.0.1", port + 3), 20); // 假的 Paddle API：主埠 + 3
            api.createContext("/", PaddleTest::apiHandle); api.start();
            try { tests(); } finally { stopServer(); api.stop(0); }
            System.out.println("RESULT paddle pass=" + pass + " fail=" + fail);
            System.exit(fail == 0 ? 0 : 1);
        }

        static void tests() throws Exception {
            long ms0 = startServer();
            System.out.println("MEASURE Paddle 模式啟動到能回應（含啟動對帳）" + ms0 + " 毫秒");
            serverPub = KeyFactory.getInstance("EC").generatePublic(new X509EncodedKeySpec(Base64.getDecoder().decode(Files.readString(data.resolve("keys/server-public.b64"), StandardCharsets.US_ASCII))));
            String ts = "" + System.currentTimeMillis();
            HttpResponse<String> r;

            // ---- 通知的埠只開一條路徑（F4） ----
            r = http.send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + wport + "/admin/state")).build(), HttpResponse.BodyHandlers.ofString());
            check("[PC1] 通知的埠上 /admin/state → 404（只開 /webhooks/paddle）", r.statusCode() == 404, r.statusCode() + "");
            r = http.send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + wport + "/webhooks/paddle")).build(), HttpResponse.BodyHandlers.ofString());
            check("[PC1] GET /webhooks/paddle → 405", r.statusCode() == 405, r.statusCode() + "");

            // ---- 訂閱頁（行為 2、5） ----
            expect("[PC1] 結帳頁是 email 表單（下一步：付款）", get("/checkout"), 200, "id=next");
            expect("[PC1] email 格式不對 → 400", form("/start", "email=abc"), 400, "請填一個有效的 email");
            expect("[S1] POST /start email 255 字 → 400，說明原因", form("/start", "email=" + URLEncoder.encode(LimitsTest.E255, StandardCharsets.UTF_8)), 400, "請填一個有效的 email");
            check("[S1] POST /start email 254 字 → 200 付款頁", checkout(LimitsTest.E254)[0].equals("200"), "");
            expect("[PC1] Paddle 模式沒有假付款 POST /pay → 404", form("/pay", "email=a%40example.com"), 404, "找不到這一頁");
            get("/checkout?email=url" + ts + "%40example.com&x=1");
            check("[S5] 網址上的 email 不寫進紀錄，其他參數照寫", serverLog().contains("REQ GET /checkout?email=…&x=1") && !serverLog().contains("url" + ts), "");
            apiFails = true;
            r = form("/start", "email=" + URLEncoder.encode("pc1+fail" + ts + "@example.com", StandardCharsets.UTF_8));
            apiFails = false;
            check("[PC1] 向 Paddle 查詢失敗 → 不開結帳，請買家稍後再試（行為 5）", r.statusCode() == 503 && r.body().contains("稍後再試") && !r.body().contains("Paddle.Checkout.open"), brief(r));
            check("[S5][S6] 查詢失敗的紀錄（PRECHECK error）在 requests.log，不在 server.log，沒有 email", Files.readString(data.resolve("requests.log"), StandardCharsets.UTF_8).lines().anyMatch(l -> l.contains(" PRECHECK error ")) && !Files.readString(data.resolve("server.log"), StandardCharsets.UTF_8).contains("PRECHECK") && !serverLog().contains("pc1+fail" + ts) && !serverLog().contains("pc1%2Bfail" + ts), "");
            // S4：10 秒只算收請求的時間。內容已收完、處理要 12 秒（假 Paddle 慢 12 秒才回）的請求要正常回答
            apiDelayMs = 12_000;
            long slow0 = System.currentTimeMillis();
            String[] slow = checkout("s4+slow" + ts + "@example.com");
            long slowMs = System.currentTimeMillis() - slow0;
            apiDelayMs = 0;
            check("[S4] 內容已收完、處理要 12 秒（假 Paddle 慢回應）的請求不被切斷 → 200 付款頁", slow[0].equals("200") && slow[1].contains("Paddle.Checkout.open") && slowMs >= 12_000, slowMs + " 毫秒");

            // ---- 新 email → 結帳（行為 4） ----
            String typedA = "  PC1+A" + ts + "@Example.com ", emailA = typedA.trim().toLowerCase(Locale.ROOT);
            String[] coA = checkout(typedA);
            check("[PC1] 新 email → 200 付款頁，開 Paddle 結帳", coA[0].equals("200") && coA[1].contains("cdn.paddle.com/paddle/v2/paddle.js") && coA[1].contains("Paddle.Checkout.open"), coA[0]);
            check("[PC1] 結帳帶入 email（轉小寫、去空白）而且鎖住（allowLogout:false）", coA[1].contains("customer:{email:\"" + emailA + "\"}") && coA[1].contains("allowLogout:false") && coA[1].contains("id=pay-email>" + emailA + "<"), emailA);
            check("[PC1] 結帳用設定檔的價格和 client token", coA[1].contains("priceId:\"" + PRICE + "\"") && coA[1].contains("token:\"" + TOKEN + "\""), "");
            check("[S5] 付款頁帶結帳編號（ord_ 加 20 字）和完成頁 token（結帳編號 - 32 字的簽章）", coA[3] != null && coA[3].matches("ord_[a-z0-9]{20}") && coA[2] != null && coA[2].matches(Pattern.quote(coA[3]) + "-[A-Za-z0-9_-]{32}"), coA[2] + "");
            // ---- paddle-live PL1：sandbox 的 key → sandbox；頁尾；管理埠 ----
            String coPage = get("/checkout").body();
            check("[PL1] sandbox 的 key：結帳頁顯示「測試卡不會真的收費」", coPage.contains("id=sandbox-note") && coPage.contains("測試卡不會真的收費"), "");
            check("[PL1] sandbox 的 key：付款頁把結帳視窗設成 sandbox", coA[1].contains("Paddle.Environment.set('sandbox');"), "");
            check("[PL1] sandbox 的 key：/admin/state 寫 env=sandbox", get("/admin/state").body().contains("\"env\":\"sandbox\""), "");
            check("[PL1] Paddle 模式的訂閱頁、結帳頁、付款頁、完成頁（確認中）的頁尾有三個連結",
                footerOk(get("/subscribe").body(), "https://qilinfish.com") && footerOk(coPage, "https://qilinfish.com") && footerOk(coA[1], "https://qilinfish.com")
                && footerOk(get("/thanks?t=" + coA[2]).body(), "https://qilinfish.com"), "");
            adminLockdown("[PL1] Paddle 模式：");
            defaultPayPage("sandbox", TOKEN);
            HttpResponse<String> th = get("/thanks?t=" + coA[2]);
            check("[PC1] 付款後完成頁先顯示「正在確認付款」，沒有 JavaScript 時每 2 秒重新整理（行為 6、F5）", th.statusCode() == 200 && th.body().contains("id=confirming") && th.body().contains("<noscript><meta http-equiv=refresh content=2></noscript>") && codeOn(th.body()) == null, brief(th));
            expect("[PC1] /thanks/status → confirming", get("/thanks/status?t=" + coA[2]), 200, "{\"state\":\"confirming\"}");
            expect("[PC1] 錯的完成頁 token → 404", get("/thanks?t=" + b64u(new byte[24])), 404, "找不到這筆訂閱");

            // ---- 驗簽（行為 13） ----
            FSub sa = fsub(emailA, coA[3]);
            String bodyA = event("evt_selftest_a1", "subscription.created", sa);
            long now = Instant.now().getEpochSecond();
            check("[PC1] 用別的 secret 簽的通知 → 401", hook(bodyA, sign(bodyA, "wrong-secret", now)).statusCode() == 401, "");
            check("[PC1] 沒有 Paddle-Signature → 401", hook(bodyA, null).statusCode() == 401, "");
            check("[PC1] 簽章時間差 60 秒（重播）→ 401", hook(bodyA, sign(bodyA, SECRET, now - 60)).statusCode() == 401, "");
            check("[PC1] 內容被改過（簽章是原文的）→ 401", hook(bodyA.replace("\"status\":\"active\"", "\"status\":\"past_due\""), sign(bodyA, SECRET, now)).statusCode() == 401, "");
            check("[PC1] 簽章格式壞掉 → 401", hook(bodyA, "garbage").statusCode() == 401, "");
            check("[PC1] 驗簽失敗的通知沒有建立訂閱，完成頁還在確認", local(sa.id) == null && get("/thanks?t=" + coA[2]).body().contains("id=confirming"), "");
            check("[PC1] 驗簽失敗計數 5", counter("signature_failed") == 5, counter("signature_failed") + "");
            // S4：通知的內容最多 1 MB（1048576 bytes）：剛好 1 MB 照常驗簽（沒簽章 → 401），多 1 byte → 413
            String atLimit = "{\"x\":\"" + "a".repeat(1024 * 1024 - 8) + "\"}";
            check("[S4] 通知剛好 1048576 bytes（沒簽章）→ 照常驗簽 401", hook(atLimit, null).statusCode() == 401, atLimit.length() + " bytes");
            check("[S4] 通知 1048577 bytes → 413", hook(atLimit + " ", null).statusCode() == 413, "");

            // ---- 模擬器的通知、別的價格（行為 14） ----
            String sim = event("ntfsimevt_selftest1", "subscription.created", sa);
            r = hook(sim, sign(sim, SECRET, Instant.now().getEpochSecond()));
            check("[PC1] 模擬器的通知（ntfsimevt_）→ 200 但不進流程", r.statusCode() == 200 && local(sa.id) == null && counter("drop-simulation") == 1, "");
            FSub other = fsub(emailA, coA[3]); other.price = OTHER_PRICE;
            r = send("evt_selftest_other1", "subscription.created", other);
            check("[PC1] 別的價格的通知 → 200 但丟掉，不建立訂閱", r.statusCode() == 200 && local(other.id) == null && counter("drop-price") == 1 && get("/thanks?t=" + coA[2]).body().contains("id=confirming"), "");
            fsubs.remove(other.id);

            // ---- 驗過簽章的付款通知 → 授權碼（行為 6、7） ----
            Path exe = data.resolve("downloads/Trunifact-0.0.0-selftest.exe");
            Files.write(exe, new byte[]{1, 2, 3});
            long mails0 = mails();
            r = send("evt_selftest_a1", "subscription.created", sa);
            String[] la = local(sa.id);
            check("[PC1] 驗過簽章的訂閱通知 → 200，建立一份 active 訂閱，email 用 Paddle 的客戶資料（F2）", r.statusCode() == 200 && la != null && la[3].equals("active") && la[1].equals(emailA), Arrays.toString(la));
            th = get("/thanks?t=" + coA[2]);
            String codeA = codeOn(th.body());
            check("[PC1] 完成頁顯示授權碼和下載按鈕", codeA != null && codeA.matches("TRUN-[A-Z2-9]{4}-[A-Z2-9]{4}-[A-Z2-9]{4}") && codeA.equals(la[2]) && th.body().contains("id=download"), codeA);
            expect("[PC1] /thanks/status → active", get("/thanks/status?t=" + coA[2]), 200, "{\"state\":\"active\"}");
            String mail = get("/admin/outbox/latest?kind=code").body();
            check("[PC1] 第一次變成有效時寫一封授權碼信（行為 7）", mails() == mails0 + 1 && mail.contains("To: " + emailA) && mail.contains(codeA), mail.split("\n")[0]);
            String iA = install();
            check("[PC1] 用這個授權碼啟用 → 200 金鑰", keyOk(actCode(codeA, iA), la[0], iA), "");

            // ---- 擋住已有有效訂閱的 email（行為 3、D2） ----
            long am0 = alreadyMails(emailA);
            String[] dup = checkout(emailA.toUpperCase(Locale.ROOT));
            check("[PC1] 同一個 email（大寫）再訂閱 → 409「這個 email 已經有訂閱」，細節寄到信箱，不開結帳（S3）", dup[0].equals("409") && dup[1].contains("<h1 class=bad id=blocked>這個 email 已經有訂閱</h1>")
                && dup[1].contains(emailA + " 不用再訂一次。細節已寄到這個信箱。") && !dup[1].contains("Paddle.Checkout.open"), dup[0]);
            String amA = alreadyMail(emailA);
            check("[S3] 寄一封英文信給這個 email：已經有訂閱、授權碼在當初的信裡、可以用驗證碼啟用", alreadyMails(emailA) == am0 + 1 && amA != null && amA.contains("Subject: Your Trunifact subscription\n")
                && amA.contains("already has an Early Access subscription") && amA.contains("8-character verification code") && !amA.contains("charge failed") && !CJK.matcher(amA).find(), "");
            check("[S3] 取消後反悔的指路（D18）改寫在信裡，連到 <public-url>/en/billing", amA != null && amA.contains("select \"Don't cancel\"") && amA.contains(base + "/en/billing"), "");
            check("[PL1] 被擋的頁面頁尾有三個連結", footerOk(dup[1], "https://qilinfish.com"), "");
            Files.writeString(data.resolve("page-blocked.html"), dup[1], StandardCharsets.UTF_8);
            String emailB = "pc1+b" + ts + "@example.com";
            fsub(emailB, null); // 只在 Paddle 有（例如通知還沒到），本機沒有
            String[] coB = checkout(emailB);
            check("[PC1] 只在 Paddle 有有效訂閱的 email → 409（向 Paddle 查）", coB[0].equals("409") && coB[1].contains("這個 email 已經有訂閱") && alreadyMail(emailB) != null, coB[0]);
            String emailC = "pc1+c" + ts + "@example.com";
            customer(emailC); // 只開過結帳沒付款：有 customer、沒有訂閱
            String[] coC = checkout(emailC);
            check("[PC1] 有 customer 但沒有訂閱的 email → 可以結帳", coC[0].equals("200") && coC[1].contains("Paddle.Checkout.open"), coC[0]);
            FSub sc = fsub(emailC, null); sc.status = "past_due";
            String[] coC2 = checkout(emailC);
            String amC = alreadyMail(emailC);
            check("[S3] 扣款失敗的訂閱 → 同樣的 409 頁（換掉 email 後逐字相同），頁面不提扣款", coC2[0].equals("409") && coC2[1].replace(emailC, "X").equals(coB[1].replace(emailB, "X"))
                && !coC2[1].contains("扣款") && !coC2[1].contains("付款方式") && !coC2[1].contains("/billing"), coC2[0]);
            check("[S3] 扣款失敗的信：最近一次扣款失敗、更新付款方式，連到 <public-url>/en/billing（行為 3）", amC != null && amC.contains("the most recent charge failed") && amC.contains("Update your payment method")
                && amC.contains(base + "/en/billing") && !CJK.matcher(amC).find(), "");
            Files.writeString(data.resolve("page-blocked-past-due.html"), coC2[1], StandardCharsets.UTF_8);
            Files.writeString(data.resolve("mail-already-active.txt"), amA == null ? "" : amA, StandardCharsets.UTF_8);
            Files.writeString(data.resolve("mail-already-past-due.txt"), amC == null ? "" : amC, StandardCharsets.UTF_8);
            String emailN2 = "s3+new" + ts + "@example.com";
            String[] n1 = checkout(emailN2), n2 = checkout(emailN2);
            check("[S3] 新的買家 → 直接 200 付款頁，不寄信", n1[0].equals("200") && n1[1].contains("Paddle.Checkout.open") && alreadyMail(emailN2) == null, n1[0]);
            check("[S3] 同一個新 email 送兩次 → 兩個不同的結帳編號和完成頁 token（不沿用）", n2[0].equals("200") && n1[3] != null && n2[3] != null && !n1[3].equals(n2[3]) && n1[2] != null && !n1[2].equals(n2[2]), n1[3] + " / " + n2[3]);
            fsubs.remove(sc.id); fsubs.remove(fsubs.values().stream().filter(s -> customers.get(s.customer).equals(emailB)).findFirst().get().id);

            // =================== PC2 ===================
            // ---- /billing（介面） ----
            r = get("/billing");
            check("[PC2] Paddle 模式 GET /billing → 302 到 customer portal 的登入頁", r.statusCode() == 302 && r.headers().firstValue("Location").orElse("").equals(PORTAL), r.statusCode() + " " + r.headers().firstValue("Location").orElse(""));

            // ---- 重複的通知（行為 15） ----
            long mails1 = mails();
            r = send("evt_selftest_a1", "subscription.created", sa);
            check("[PC2] 同一個通知再到一次 → 200，只處理一次（沒有再寫信）", r.statusCode() == 200 && counter("duplicate") == 1 && mails() == mails1, "duplicate=" + counter("duplicate"));
            r = send("evt_selftest_a1", "subscription.created", sa);
            check("[PC2] 第三次也只算重複", r.statusCode() == 200 && counter("duplicate") == 2 && mails() == mails1, "");

            // ---- 期末取消：仍是 active，照常派送金鑰（行為 9） ----
            update("evt_selftest_a2", sa, "active", "cancel");
            la = local(sa.id);
            check("[PC2] 期末取消（active + scheduled_change cancel）→ 本機記下排定的變更", la[3].equals("active") && la[4].contains("cancel@"), Arrays.toString(la));
            check("[PC2] 期末取消後照常派送金鑰", keyOk(key(iA), la[0], iA), "");

            // ---- 扣款失敗（行為 10、D6） ----
            update("evt_selftest_a3", sa, "past_due", null);
            expectErr("[PC2] 扣款失敗 → /api/key 403 subscription-past_due", key(iA), 403, "subscription-past_due");
            expectErr("[PC2] 扣款失敗 → 用授權碼啟用 403 subscription-past_due", actCode(codeA, iA), 403, "subscription-past_due");
            String[] coA3 = checkout(emailA);
            check("[PC2] 扣款失敗時同一個 email 再訂閱 → 409，信裡說扣款失敗、連到 /en/billing（S3）", coA3[0].equals("409") && coA3[1].contains("這個 email 已經有訂閱")
                && alreadyMail(emailA).contains("the most recent charge failed") && alreadyMail(emailA).contains(base + "/en/billing"), coA3[0]);

            // ---- 舊通知不蓋新狀態（行為 15） ----
            sa.status = "active"; sa.updated = Instant.ofEpochSecond(clock - 30).toString(); // 比扣款失敗那一則早
            send("evt_selftest_a0_late", "subscription.updated", sa);
            la = local(sa.id);
            check("[PC2] 比較舊的通知（active）晚到 → 狀態還是 past_due", la[3].equals("past_due") && counter("stale") == 1, Arrays.toString(la) + " stale=" + counter("stale"));
            expectErr("[PC2] 舊通知之後 /api/key 還是 403 subscription-past_due", key(iA), 403, "subscription-past_due");
            update("evt_selftest_a4", sa, "active", null);
            check("[PC2] 換卡成功（比較新的 active）→ 200 金鑰", keyOk(key(iA), la[0], iA), "");

            // ---- 暫停：這一輪不用，萬一出現回既有代碼（行為 21） ----
            update("evt_selftest_a5", sa, "paused", null);
            expectErr("[PC2] paused（這一輪不用）→ /api/key 403 subscription-past_due（不加新代碼）", key(iA), 403, "subscription-past_due");
            update("evt_selftest_a6", sa, "active", null);

            // ---- 同一個 email 第二份有效訂閱：只寫警告（已知限度 1） ----
            FSub sa2 = fsub(emailA, null);
            send("evt_selftest_w1", "subscription.created", sa2);
            check("[PC2] 同一個 email 出現第二份有效訂閱 → 紀錄寫警告", serverLog().contains("WARNING second-valid-subscription email=" + emailA), "");
            update("evt_selftest_w2", sa2, "canceled", null);

            // ---- 立即取消（行為 10） ----
            update("evt_selftest_a7", sa, "canceled", null);
            expectErr("[PC2] 立即取消 → /api/key 403 subscription-canceled", key(iA), 403, "subscription-canceled");
            expectErr("[PC2] 立即取消 → 用授權碼啟用 403 subscription-canceled", actCode(codeA, iA), 403, "subscription-canceled");
            expectErr("[PC2] 立即取消 → 用 email 驗證碼啟用 403 subscription-canceled", finish(emailA, otpFor(emailA), iA), 403, "subscription-canceled");

            // ---- 重新訂閱：新的訂閱、新的授權碼，舊的不能用（行為 11、12、D3） ----
            String[] coA2 = checkout(emailA);
            check("[PC2] 取消後同一個 email → 可以結帳", coA2[0].equals("200") && coA2[1].contains("Paddle.Checkout.open"), coA2[0]);
            FSub sb = fsub(emailA, coA2[3]);
            send("evt_selftest_b1", "subscription.created", sb);
            String[] lb = local(sb.id);
            String codeB = codeOn(get("/thanks?t=" + coA2[2]).body());
            check("[PC2] 重新訂閱 → 新的訂閱、新的授權碼", lb != null && !lb[0].equals(la[0]) && codeB != null && !codeB.equals(codeA) && codeB.equals(lb[2]), codeA + " → " + codeB);
            expectErr("[PC2] 舊授權碼啟用 → 403 subscription-canceled", actCode(codeA, iA), 403, "subscription-canceled");
            check("[PC2] 這台電腦用新授權碼重新啟用 → 200，金鑰是新的訂閱", keyOk(actCode(codeB, iA), lb[0], iA), "");
            check("[PC2] /api/key → 新的訂閱的金鑰", keyOk(key(iA), lb[0], iA), "");
            String iA2 = install();
            check("[PC2] email 驗證碼找到有效的那一份（新的訂閱）", keyOk(finish(emailA, otpFor(emailA), iA2), lb[0], iA2), "");
            long codeMails; try (var st = Files.list(data.resolve("outbox"))) { codeMails = st.filter(f -> f.toString().endsWith("-code.txt")).count(); }
            check("[PC2] 授權碼信每份訂閱各一封（第一份、第二份、重新訂閱）", codeMails == 3, codeMails + " 封");

            // ---- 處理失敗 → 500、不算看過；Paddle 重送時處理（行為 15、16） ----
            String emailD = "pc1+d" + ts + "@example.com";
            FSub sd = fsub(emailD, null);
            apiFails = true;
            r = send("evt_selftest_d1", "subscription.created", sd);
            apiFails = false;
            check("[PC2] 處理時查不到客戶資料 → 500（讓 Paddle 重送），沒有建立訂閱", r.statusCode() == 500 && local(sd.id) == null, r.statusCode() + "");
            r = send("evt_selftest_d1", "subscription.created", sd);
            check("[PC2] 同一個通知重送 → 200，這次處理（沒被當成重複）", r.statusCode() == 200 && local(sd.id) != null, r.statusCode() + "");

            // ---- 停機時漏掉的通知 → 啟動對帳（行為 16） ----
            stopServer();
            sb.status = "canceled"; sb.updated = nextTime();                 // 停機時取消
            String emailE = "pc1+e" + ts + "@example.com"; FSub se = fsub(emailE, null);   // 停機時新訂閱
            String emailF = "pc1+f" + ts + "@example.com"; FSub sf = fsub(emailF, null); sf.status = "canceled"; // 停機時訂了又取消
            // S5 以前的 orders.tsv：一筆沒付款的（有 email，要丟掉）、一筆已付款的（token 是亂數，完成頁要照樣打得開）
            String oldUnpaid = "pc1+old" + ts + "@example.com", tokLinked = b64u(new byte[24]).replace('A', 'k');
            Files.writeString(data.resolve("orders.tsv"), String.join("\t", "ord_selftestold", b64u(new byte[24]).replace('A', 'o'), oldUnpaid, Instant.now().minusSeconds(86400).toString(), "-") + "\n"
                + String.join("\t", "ord_selftestlinked", tokLinked, emailA, Instant.now().minusSeconds(30 * 86400).toString(), la[0]) + "\n", StandardCharsets.UTF_8, StandardOpenOption.APPEND);
            int calls0 = apiCalls;
            long ms = startServer();
            String syncLine = serverLog().lines().filter(l -> l.contains("SYNC ") && l.contains(" startup listed=")).reduce((x, y) -> y).orElse("");
            System.out.println("MEASURE 重啟到能回應 " + ms + " 毫秒；" + syncLine.replaceAll(".*SYNC ", "對帳 "));
            lb = local(sb.id);
            check("[PC2] 重啟後對帳：停機時取消的訂閱變成 canceled", lb != null && lb[3].equals("canceled"), Arrays.toString(lb));
            expectErr("[PC2] 重啟後這台電腦 /api/key → 403 subscription-canceled", key(iA2), 403, "subscription-canceled");
            String[] le = local(se.id);
            check("[PC2] 重啟後對帳：停機時的新訂閱補建，寫授權碼信", le != null && le[3].equals("active") && get("/admin/outbox/latest?kind=code").body().contains("To: " + emailE), Arrays.toString(le));
            check("[PC2] 重啟後對帳：本機沒有、已取消的訂閱不補建", local(sf.id) == null, "");
            check("[PC2] 對帳向 Paddle 查過（假 API 有收到請求）", apiCalls > calls0 && syncLine.contains("listed="), (apiCalls - calls0) + " 次");
            r = send("evt_selftest_a1", "subscription.created", sa);
            check("[PC2] 重啟後，處理過的通知還是只算重複（去重紀錄存在資料夾）", r.statusCode() == 200 && counter("duplicate") == 1, "duplicate=" + counter("duplicate"));
            String ost = get("/admin/state").body();
            check("[S5] 重啟時丟掉 S5 以前存的沒付款結帳，紀錄寫 dropped-unpaid-orders=1；orders.tsv 裡沒有那個 email", !ost.contains("ord_selftestold") && serverLog().contains("dropped-unpaid-orders=1")
                && !Files.readString(data.resolve("orders.tsv"), StandardCharsets.UTF_8).contains(oldUnpaid), "");
            HttpResponse<String> tl = get("/thanks?t=" + tokLinked);
            check("[S5] S5 以前存的已付款結帳，原來的 token 照樣打得開完成頁", ost.contains("ord_selftestlinked") && tl.statusCode() == 200 && tl.body().contains("id=sub-status"), brief(tl));
            r = get("/billing");
            check("[PC2] 重啟後 /billing 還是 302 到 portal", r.statusCode() == 302 && r.headers().firstValue("Location").orElse("").equals(PORTAL), "");
            englishPaddle(ts);
            alreadyMailLimit(ts);
            payThenStore(ts);
            blockingFixes(ts);

            // ---- paddle-live PL1：正式環境的 key（假的）加假的 API ----
            stopServer();
            String[] rj = startServerExpectFail("legacykeywithoutprefix0123456789", TOKEN);
            check("[PL1] API key 不是 pdl_sdbx_ 也不是 pdl_live_ 開頭 → 不啟動，說明原因，輸出裡沒有 key", !rj[0].equals("0") && !rj[0].equals("timeout")
                && rj[1].contains("分不出 sandbox 或正式環境") && !rj[1].contains("legacykeywithoutprefix"), "結束碼 " + rj[0]);
            rj = startServerExpectFail(LIVE_KEY, TOKEN);
            check("[PL1] 正式環境的 key 配 sandbox 的 client token（test_）→ 不啟動", !rj[0].equals("0") && !rj[0].equals("timeout") && rj[1].contains("client token 要是 live_ 開頭"), "結束碼 " + rj[0]);
            rj = startServerExpectFail(KEY, LIVE_TOKEN);
            check("[PL1] sandbox 的 key 配正式環境的 client token（live_）→ 不啟動", !rj[0].equals("0") && !rj[0].equals("timeout") && rj[1].contains("client token 要是 test_ 開頭"), "結束碼 " + rj[0]);
            key = LIVE_KEY; token = LIVE_TOKEN;
            startServer();
            String liveState = get("/admin/state").body();
            check("[PL1] 正式環境的 key（pdl_live_）→ env=live，對帳用 --paddle-api 指的假 API", liveState.contains("\"env\":\"live\"") && serverLog().contains("PADDLE env=live"), "");
            String liveCo = get("/checkout").body();
            check("[PL1] 正式環境：結帳頁和頁首都沒有「測試卡不會真的收費」「不會真的收費」", !liveCo.contains("不會真的收費") && !liveCo.contains("sandbox") && liveCo.contains("<div class=top id=top>Trunifact 訂閱</div>"), "");
            String[] coL = checkout("pl1+live" + ts + "@example.com");
            check("[PL1] 正式環境：付款頁開結帳，但不呼叫 Paddle.Environment.set（結帳視窗是正式環境）",
                coL[0].equals("200") && coL[1].contains("Paddle.Checkout.open") && !coL[1].contains("Paddle.Environment.set") && coL[1].contains("token:\"" + LIVE_TOKEN + "\""), coL[0]);
            check("[PL1] 正式環境：付款頁的頁首和頁尾", !coL[1].contains("不會真的收費") && footerOk(coL[1], "https://qilinfish.com"), "");
            defaultPayPage("live", LIVE_TOKEN);
            Files.writeString(data.resolve("page-live-checkout.html"), liveCo, StandardCharsets.UTF_8);
            Files.writeString(data.resolve("page-live-pay.html"), coL[1], StandardCharsets.UTF_8);
            stopServer();
            key = KEY; token = TOKEN;

            // ---- 紀錄裡沒有密鑰（F3） ----
            String logs = serverLog() + Files.readString(data.resolve("server.out"), StandardCharsets.ISO_8859_1);
            check("[PC1] 紀錄裡沒有 API key、client token、通知的 secret（sandbox 和正式環境兩組）", !logs.contains(KEY) && !logs.contains(TOKEN) && !logs.contains(SECRET)
                && !logs.contains(LIVE_KEY) && !logs.contains(LIVE_TOKEN), "");
            check("[PC1] 全部回應都沒有 Set-Cookie", cookies == 0, cookies + " 個");
        }
    }
    // =====================================================================================================
    // 資安修補 S1–S6 的邊界自測：java SelfTest.java --limits --port 18081 --data <空的資料夾>
    // 自己用假付款模式啟動和停止伺服器（用 port 和 port+2）。限速用小的值：同一個 email 一小時 2 次、間隔 0 秒、非客戶最多記 3 個。
    // =====================================================================================================
    static final class LimitsTest {
        static final String E254 = "a".repeat(64) + "@" + "b".repeat(185) + ".com", E255 = "a".repeat(64) + "@" + "b".repeat(186) + ".com";
        static Process server;
        static Path lsrc;
        static List<String> jvm = List.of(); // 伺服器的 JVM 參數（-D…）
        static void startServer(String... extra) throws Exception {
            String jexe = ProcessHandle.current().info().command().orElse("java");
            List<String> cmd = new ArrayList<>(List.of(jexe));
            cmd.addAll(jvm);
            cmd.addAll(List.of(lsrc.toString(), "--port", "" + URI.create(base).getPort(), "--data", data.toString(),
                "--otp-min-gap-seconds", "0", "--otp-max-per-hour", "2", "--otp-starts-max", "3"));
            cmd.addAll(List.of(extra));
            ProcessBuilder pb = new ProcessBuilder(cmd);
            pb.environment().remove("CF_ACCOUNT_ID"); pb.environment().remove("CF_EMAIL_API_TOKEN");
            pb.redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.appendTo(data.resolve("server.out").toFile()));
            server = pb.start();
            for (int i = 0; i < 300; i++) {
                try { if (get("/admin/state").statusCode() == 200) return; } catch (java.io.IOException e) { /* 還沒好 */ }
                if (!server.isAlive()) break;
                Thread.sleep(100);
            }
            throw new IllegalStateException("邊界自測的伺服器沒有啟動；看 " + data.resolve("server.out"));
        }
        static void stopServer() throws Exception { if (server != null && server.isAlive()) { server.destroyForcibly(); server.waitFor(); } server = null; }
        static final int MAX = 16 * 1024; // 主埠、管理埠的上限（LicenseServer.MAX_BODY）
        static String pad(String body, int n) { return body + " ".repeat(n - body.getBytes(StandardCharsets.UTF_8).length); }
        /** 不帶 Content-Length（chunked）送 n bytes 的空白。 */
        static HttpResponse<String> chunked(String path, int n) throws Exception {
            byte[] b = new byte[n]; Arrays.fill(b, (byte) ' ');
            HttpRequest r = HttpRequest.newBuilder(URI.create(base + path)).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofInputStream(() -> new java.io.ByteArrayInputStream(b))).build();
            return http.send(r, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        }
        static String slowFirst = "";
        /** 送完標頭（Content-Length: 100），之後每秒送 1 byte。回連線被伺服器關掉時過了幾毫秒；20 秒還沒關回 -1。slowFirst 記伺服器有沒有回東西。 */
        static long slowSend(String path) throws Exception {
            try (java.net.Socket so = new java.net.Socket("127.0.0.1", URI.create(base).getPort())) {
                so.setSoTimeout(20_000);
                var out = so.getOutputStream();
                long t0 = System.currentTimeMillis();
                out.write(("POST " + path + " HTTP/1.1\r\nHost: 127.0.0.1\r\nContent-Type: application/json\r\nContent-Length: 100\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
                out.flush();
                Thread w = new Thread(() -> { try { for (int i = 0; i < 25; i++) { Thread.sleep(1000); out.write(' '); out.flush(); } } catch (Exception e) { /* 連線關了 */ } });
                w.setDaemon(true); w.start();
                try { int c = so.getInputStream().read(); slowFirst = c < 0 ? "沒有回應" : "回應的第一個字 " + (char) c; }
                catch (java.net.SocketTimeoutException e) { slowFirst = "20 秒內沒有關"; return -1; }
                catch (java.io.IOException e) { slowFirst = "沒有回應"; } // 連線被重設，也是關掉了
                return System.currentTimeMillis() - t0;
            }
        }
        static String logs() throws Exception {
            StringBuilder b = new StringBuilder();
            try (var st = Files.list(data)) { for (Path f : st.filter(f -> f.getFileName().toString().matches("(server|requests)\\.log(\\.\\d+)?")).sorted().toList()) b.append(Files.readString(f, StandardCharsets.UTF_8)); }
            return b.toString();
        }
        static void run(int p, Path dataDir) throws Exception {
            if (p == 0) throw new IllegalArgumentException("邊界自測要 --port");
            base = "http://127.0.0.1:" + p; adminBase = "http://127.0.0.1:" + (p + 2);
            data = dataDir.toAbsolutePath(); Files.createDirectories(data);
            lsrc = Paths.get(System.getProperty("jdk.launcher.sourcefile", "SelfTest.java")).toAbsolutePath().getParent().resolve("LicenseServer.java");
            try { startServer(); tests(); } finally { stopServer(); }
            System.out.println("RESULT limits pass=" + pass + " fail=" + fail);
            System.exit(fail == 0 ? 0 : 1);
        }
        static void tests() throws Exception {
            serverPub = KeyFactory.getInstance("EC").generatePublic(new X509EncodedKeySpec(Base64.getDecoder().decode(Files.readString(data.resolve("keys/server-public.b64"), StandardCharsets.US_ASCII))));
            String buyer = "limits+" + System.currentTimeMillis() + "@example.com";
            HttpResponse<String> pay = form("/pay", "plan=early-access&email=" + URLEncoder.encode(buyer, StandardCharsets.UTF_8));
            String thanks = get(pay.headers().firstValue("Location").orElse("/x")).body();
            String code = thanks.replaceAll("(?s).*id=license-code>([A-Z0-9-]+)<.*", "$1"), sub = thanks.replaceAll("(?s).*訂閱編號 (sub_[a-z0-9]+)<.*", "$1");
            String i1 = install(), i2 = install();
            check("[S1] 授權碼啟用照常 → 金鑰驗得過", keyOk(actCode(code, i1), sub, i1), code);
            expect("[S1] 客戶第 1 次要驗證碼 → 200", start(buyer), 200, "{\"ok\":true}");
            check("[S1] 用驗證碼啟用照常 → 金鑰驗得過", keyOk(finish(buyer, otpFromMail(), i2), sub, i2), "");

            // ---- S2：驗證碼不分大小寫、忽略空白和連字號；email 的不同寫法 ----
            String ts = "" + System.currentTimeMillis(), kris = "kris+" + ts + "@example.com";
            HttpResponse<String> pk = form("/pay", "plan=early-access&email=" + URLEncoder.encode(kris, StandardCharsets.UTF_8));
            String subK = get(pk.headers().firstValue("Location").orElse("/x")).body().replaceAll("(?s).*訂閱編號 (sub_[a-z0-9]+)<.*", "$1"), i3 = install();
            long mk = mails();
            expect("[S2] 客戶要驗證碼 → 200", start(kris), 200, "{\"ok\":true}");
            String otpK1 = otpFromMail();
            // K（U+212A，Kelvin 符號）小寫後就是 k：同一個地址，找得到這份訂閱，也和原來的寫法共用限速（這次一小時 2 次）
            HttpResponse<String> kv = start("\u212Aris+" + ts + "@example.com");
            String otpK2 = otpFromMail();
            check("[S2] K 換成 U+212A 的寫法 → 200，是同一份訂閱：寄出新的驗證碼", kv.statusCode() == 200 && mails() == mk + 2 && !otpK2.equals(otpK1), brief(kv));
            check("[S2] 兩種寫法共用一份限速：原來的寫法第 3 次 → 429", start(kris).statusCode() == 429, "");
            // ı（U+0131）、ſ（U+017F）：equalsIgnoreCase 會當成 i、s，統一寫法後不是這個客戶：回答和非客戶一樣，不寄信，也拿不到客戶的驗證碼
            HttpResponse<String> dv = start("kr\u0131s+" + ts + "@example.com"), sv = start("kri\u017F+" + ts + "@example.com");
            check("[S2] ı、ſ 的寫法 → 200（和非客戶一樣），不寄信", dv.statusCode() == 200 && sv.statusCode() == 200 && mails() == mk + 2, dv.statusCode() + "/" + sv.statusCode() + "，信 " + (mails() - mk) + " 封");
            expectErr("[S2] 用 ı 的寫法交客戶的驗證碼 → 403 bad-otp", finish("kr\u0131s+" + ts + "@example.com", otpK2, i3), 403, "bad-otp");
            expectErr("[S2] 用 ſ 的寫法交客戶的驗證碼 → 403 bad-otp", finish("kri\u017F+" + ts + "@example.com", otpK2, i3), 403, "bad-otp");
            expectErr("[S2] 舊的驗證碼被新的取代 → 403 bad-otp", finish(kris, otpK1, i3), 403, "bad-otp");
            String typed = " " + otpK2.toLowerCase(Locale.ROOT).replace("-", " ") + " ";
            check("[S2] 驗證碼打成小寫、中間是空白、前後有空白（「" + typed + "」）→ 200 金鑰", keyOk(finish(kris, typed, i3), subK, i3), "");
            check("[S2] 一小時 2 次用完之後，K 的寫法也 → 429", start("\u212Aris+" + ts + "@example.com").statusCode() == 429, "");

            // ---- S1：email 最長 254 字，格式不對回 400 bad-request，不記限速 ----
            expect("[S1] 254 字的 email → 200", start(E254), 200, "{\"ok\":true}");
            expectErr("[S1] 255 字的 email → 400 bad-request", start(E255), 400, "bad-request");
            expectErr("[S1] 不是 email 的字串 → 400 bad-request", start("not-an-email"), 400, "bad-request");
            expectErr("[S1] 前後有空白、去掉空白後 255 字 → 400 bad-request", start(" " + E255 + " "), 400, "bad-request");

            // ---- S1：非客戶最多記 3 個（測試用的值），滿了丟最舊的；客戶另外記，不受影響 ----
            String a = "s1a@example.com";
            HttpResponse<String> a1 = start(a), a2 = start(a), a3 = start(a);
            check("[S1] 非客戶一小時第 3 次 → 429（這次的上限是 2 次）", a1.statusCode() == 200 && a2.statusCode() == 200 && a3.statusCode() == 429, a1.statusCode() + "/" + a2.statusCode() + "/" + a3.statusCode());
            start("s1b@example.com"); start("s1c@example.com"); start("s1d@example.com"); // 254 字的那個和 a 先後被丟掉
            check("[S1] 記滿 3 個之後，最舊的被丟掉：a 的紀錄不在了 → 200", start(a).statusCode() == 200, "");
            check("[S1] 紀錄寫丟掉最舊的非客戶", logs().contains("OTP-START full, dropped the oldest non-customer"), "");
            for (int n = 0; n < 40; n++) start("stranger" + n + "@example.com");
            long m0 = mails();
            HttpResponse<String> c2 = start(buyer), c3 = start(buyer);
            check("[S1] 40 個陌生 email 之後，客戶第 2 次要驗證碼 → 200，有寄信", c2.statusCode() == 200 && mails() == m0 + 1, brief(c2) + "，信 " + (mails() - m0) + " 封");
            check("[S1] 客戶的紀錄沒有被陌生 email 擠掉：第 3 次 → 429", c3.statusCode() == 429, brief(c3));

            // ---- S4：主埠和管理埠的內容最多 16 KB（16384 bytes），超過回 413 ----
            String k = "{\"install\":\"" + i2 + "\"}";
            HttpResponse<String> r = post("/api/key", pad(k, MAX));
            check("[S4] 主埠 /api/key 內容剛好 16384 bytes → 照常換金鑰", keyOk(r, sub, i2), brief(r));
            r = post("/api/key", pad(k, MAX + 1));
            check("[S4] 主埠 /api/key 內容 16385 bytes → 413", r.statusCode() == 413, r.statusCode() + "");
            check("[S4] 主埠沒有 Content-Length（chunked）16385 bytes → 413", chunked("/api/key", MAX + 1).statusCode() == 413, "");
            check("[S4] 主埠沒有 Content-Length（chunked）16384 bytes → 照常回答（400 bad-request）", chunked("/api/key", MAX).statusCode() == 400, "");
            r = form("/pay", pad("plan=early-access&email=abc", MAX + 1));
            check("[S4] 主埠表單 POST /pay 16385 bytes → 413", r.statusCode() == 413, r.statusCode() + "");
            r = raw(base + "/download/help", "GET", pad("", MAX + 1), "text/plain");
            check("[S4] 主埠 GET 帶 16385 bytes 的內容 → 413", r.statusCode() == 413, r.statusCode() + "");
            r = raw(base + "/admin/state", "POST", pad("", MAX), "application/x-www-form-urlencoded");
            HttpResponse<String> r2 = raw(base + "/admin/state", "POST", pad("", MAX + 1), "application/x-www-form-urlencoded");
            check("[S4] 主埠的 /admin/：16384 bytes → 404，16385 bytes → 413", r.statusCode() == 404 && r2.statusCode() == 413, r.statusCode() + " " + r2.statusCode());
            r = req("POST", "/admin/ttl?seconds=86400", pad("", MAX), "application/x-www-form-urlencoded");
            r2 = req("POST", "/admin/ttl?seconds=86400", pad("", MAX + 1), "application/x-www-form-urlencoded");
            check("[S4] 管理埠：16384 bytes → 200，16385 bytes → 413", r.statusCode() == 200 && r2.statusCode() == 413, r.statusCode() + " " + r2.statusCode());
            check("[S4] 413 之後伺服器照常回答", keyOk(key(i2), sub, i2), "");

            // ---- S4：收完一個請求最多 10 秒 ----
            String startLine = logs().lines().filter(l -> l.contains(" START mode=")).findFirst().orElse("");
            check("[S4] 啟動紀錄寫 max-req-time=10s（沒有給 -Dsun.net.httpserver.maxReqTime 時的預設）", startLine.contains(" max-req-time=10s "), "");
            long ms = slowSend("/api/key");
            System.out.println("      慢慢送（標頭寫 Content-Length 100，之後每秒 1 byte）：" + ms + " 毫秒後連線被關掉，伺服器回了 " + slowFirst);
            check("[S4] 慢慢送的請求，約 10 秒後連線被關掉，沒有回應（10–13 秒）", ms >= 10_000 && ms <= 13_000 && slowFirst.equals("沒有回應"), ms + " 毫秒，" + slowFirst);
            check("[S4] 連線被關掉之後，別的請求照常回答", keyOk(key(i2), sub, i2), "");
            check("全部回應都沒有 Set-Cookie", cookies == 0, cookies + " 個");

            // ---- S6：一件事一行（換行等控制字元寫成看得見的字）、一行最多 2000 字 ----
            String forged = "2026-12-17T00:00:00Z ACTIVATE sub=sub_forged install=" + i1 + " by=code";
            r = get("/download/x%0A" + forged.replace(" ", "%20") + "%0Dy%E2%80%A8z");
            String all = logs();
            check("[S6] 路徑裡編碼的換行（%0A）→ 404，紀錄裡沒有多出一行假的 ACTIVATE", r.statusCode() == 404 && all.lines().noneMatch(l -> l.startsWith("2026-12-17T00:00:00Z ACTIVATE")), "");
            String dl = all.lines().filter(l -> l.contains("DOWNLOAD missing x")).findFirst().orElse("");
            System.out.println("      " + dl);
            check("[S6] 那一件事寫成一行：換行寫成 \\n、CR 寫成 \\r、U+2028 寫成 \\u2028", dl.endsWith("DOWNLOAD missing x\\n" + forged + "\\ry\\u2028z"), "");
            get("/x?q=" + "a".repeat(3000));
            String rq = logs().lines().filter(l -> l.contains("REQ GET /x?q=aaaa")).findFirst().orElse("");
            check("[S6] 3000 字的網址 → 那一行（含時間）截在 2000 字，最後寫原本幾字", rq.length() == 2000 && rq.endsWith("…(cut, 3013 chars)"), rq.length() + " 字：…" + rq.substring(Math.max(0, rq.length() - 30)));

            // ---- S6：重要的事寫 server.log，其他寫 requests.log ----
            actCode("TRUN-AAAA-AAAA-AAAA", install()); // ACTIVATE-CODE bad-code
            req("POST", "/admin/ttl?seconds=86400", null, null);
            String sl = Files.readString(data.resolve("server.log"), StandardCharsets.UTF_8), rl = Files.readString(data.resolve("requests.log"), StandardCharsets.UTF_8);
            List<String> noisy = List.of("REQ", "KEY", "TOO-LARGE", "OTP-START", "OTP-FINISH", "ACTIVATE-CODE", "DOWNLOAD");
            Set<String> inServer = new TreeSet<>(), inRequests = new TreeSet<>();
            sl.lines().forEach(l -> inServer.add(l.split(" ", 3)[1])); rl.lines().forEach(l -> inRequests.add(l.split(" ", 3)[1]));
            System.out.println("      server.log 的第一個字：" + inServer + "；requests.log 的第一個字：" + inRequests);
            check("[S6] server.log 沒有陌生人能大量觸發的行（REQ、KEY、TOO-LARGE、OTP-START、OTP-FINISH、ACTIVATE-CODE、DOWNLOAD）", noisy.stream().noneMatch(inServer::contains), inServer.toString());
            check("[S6] 這些行都在 requests.log", inRequests.containsAll(noisy), inRequests.toString());
            check("[S6] server.log 有啟動、載入、私鑰權限、購買、啟用、換電腦、寄信、管理的紀錄", sl.contains(" START mode=") && sl.contains(" LOAD subscriptions=") && sl.contains(" KEYFILE ") && sl.contains(" PAY sub=")
                && sl.contains(" ACTIVATE sub=") && sl.contains(" REPLACED sub=") && sl.contains(" MAIL otp to=") && sl.contains(" MAIL code to=") && sl.contains(" ADMIN-REQ POST /admin/ttl") && sl.contains(" ADMIN ttl=86400"), "");
            check("[S6] requests.log 沒有重要的事（第一個字不是 ACTIVATE、REPLACED、PAY、MAIL、START、ADMIN、LOAD、KEYFILE）", List.of("ACTIVATE", "REPLACED", "PAY", "MAIL", "START", "ADMIN", "ADMIN-REQ", "LOAD", "KEYFILE").stream().noneMatch(inRequests::contains), inRequests.toString());

            // ---- S6：換檔。測試用 1024 bytes 一個檔：requests.log 最多 40 個檔、server.log 最多 20 個檔，滿了刪最舊的 ----
            stopServer();
            startServer("--log-max-bytes", "1024");
            for (int n = 0; n < 150; n++) get("/x?fill=" + n + "&q=" + "b".repeat(300));
            List<String> rfiles = new ArrayList<>(); long biggest = 0;
            try (var st = Files.list(data)) { for (Path f : st.filter(f -> f.getFileName().toString().startsWith("requests.log")).sorted().toList()) { rfiles.add(f.getFileName().toString()); biggest = Math.max(biggest, Files.size(f)); } }
            System.out.println("      requests.log 換檔後：" + rfiles.size() + " 個檔，最大 " + biggest + " bytes");
            check("[S6] requests.log 換檔：剛好 40 個檔（requests.log、.1 到 .39），沒有 .40", rfiles.size() == 40 && Files.exists(data.resolve("requests.log.39")) && !Files.exists(data.resolve("requests.log.40")), rfiles.toString());
            check("[S6] 每個檔不超過上限（1024 bytes）", biggest <= 1024, biggest + " bytes");
            String rAll = logs();
            check("[S6] 最新的一行在 requests.log；最舊的檔已經刪掉（fill=0 不在任何一個檔）", Files.readString(data.resolve("requests.log"), StandardCharsets.UTF_8).contains("fill=149&") && !rAll.contains("fill=0&"), "");
            check("[S6] 請求的紀錄換了 40 個檔，server.log 裡的啟用紀錄（ACTIVATE）還在", Files.readString(data.resolve("server.log"), StandardCharsets.UTF_8).contains(" ACTIVATE sub=") || Files.exists(data.resolve("server.log.1")) && logs().contains(" ACTIVATE sub="), "");
            String firstStart = logs().lines().filter(l -> l.contains(" START mode=")).findFirst().orElse("?");
            for (int n = 0; n < 200; n++) req("POST", "/admin/ttl?seconds=86400", null, null);
            List<String> sfiles = new ArrayList<>(); long sbig = 0;
            try (var st = Files.list(data)) { for (Path f : st.filter(f -> f.getFileName().toString().startsWith("server.log")).sorted().toList()) { sfiles.add(f.getFileName().toString()); sbig = Math.max(sbig, Files.size(f)); } }
            System.out.println("      server.log 換檔後：" + sfiles.size() + " 個檔，最大 " + sbig + " bytes");
            check("[S6] server.log 換檔：剛好 20 個檔（server.log、.1 到 .19），沒有 .20，每個不超過 1024 bytes", sfiles.size() == 20 && Files.exists(data.resolve("server.log.19")) && !Files.exists(data.resolve("server.log.20")) && sbig <= 1024, sfiles.toString());
            check("[S6] server.log 滿了刪最舊的檔：第一次啟動的那一行已經不在", !logs().contains(firstStart), "");
            check("[S6] 換檔之後換金鑰照常、紀錄照常寫", keyOk(key(i2), sub, i2) && Files.readString(data.resolve("requests.log"), StandardCharsets.UTF_8).contains(" key install=" + i2 + " -> 200"), "");

            // ---- S4：已經用 -D 設定的照用（這裡用 3 秒重啟） ----
            stopServer();
            jvm = List.of("-Dsun.net.httpserver.maxReqTime=3");
            startServer();
            long ms3 = slowSend("/api/key");
            String startLine3 = logs().lines().filter(l -> l.contains(" START mode=")).reduce((x, y) -> y).orElse("");
            check("[S4] 用 -Dsun.net.httpserver.maxReqTime=3 啟動 → 照用：紀錄寫 3s，慢慢送的請求約 3 秒後被關掉", startLine3.contains(" max-req-time=3s ") && ms3 >= 3_000 && ms3 <= 6_000, ms3 + " 毫秒");
            jvm = List.of();
            otpSweep();
        }
        /**
         * B4：沒有訂閱的 email 要過驗證碼之後，不需要別的請求進來，過了期限就不在記憶體裡；客戶的紀錄不動。
         * 要看伺服器記憶體裡的 otpStarts，所以在這個行程裡編譯、啟動 LicenseServer（埠 port+1、管理埠 port+3，資料在 b4-data），
         * 用反射把「一小時」（otpWindowMs）改成 2 秒。伺服器照常每 10 秒清一次。這個伺服器跟著自測的行程結束。
         */
        static void otpSweep() throws Exception {
            int p = URI.create(base).getPort();
            Path classes = data.resolve("b4-classes"), d4 = data.resolve("b4-data");
            Files.createDirectories(classes);
            var err = new java.io.ByteArrayOutputStream();
            int rc = javax.tools.ToolProvider.getSystemJavaCompiler().run(null, err, err, "-encoding", "UTF-8", "-nowarn", "-d", classes.toString(), lsrc.toString());
            if (rc != 0) { check("[B4] 在自測的行程裡編譯 LicenseServer.java", false, err.toString(StandardCharsets.UTF_8)); return; }
            ClassLoader cl = new java.net.URLClassLoader(new java.net.URL[]{classes.toUri().toURL()}, SelfTest.class.getClassLoader());
            Class<?> ls = Class.forName("LicenseServer", true, cl);
            ls.getMethod("main", String[].class).invoke(null, (Object) new String[]{"--port", "" + (p + 1), "--admin-port", "" + (p + 3), "--data", d4.toString(),
                "--otp-min-gap-seconds", "0", "--otp-max-per-hour", "1000"});
            java.lang.reflect.Field win = ls.getDeclaredField("otpWindowMs"), fs = ls.getDeclaredField("otpStarts"), fsub = ls.getDeclaredField("otpStartsSubs");
            win.setAccessible(true); fs.setAccessible(true); fsub.setAccessible(true);
            win.setLong(null, 2_000);
            Map<?, ?> starts = (Map<?, ?>) fs.get(null), subs = (Map<?, ?>) fsub.get(null);
            String oldBase = base, oldAdmin = adminBase;
            base = "http://127.0.0.1:" + (p + 1); adminBase = "http://127.0.0.1:" + (p + 3);
            try {
                String ts = "" + System.currentTimeMillis(), cust = "b4cust+" + ts + "@example.com", nobody = "b4nobody+" + ts + "@example.com";
                form("/pay", "plan=early-access&email=" + URLEncoder.encode(cust, StandardCharsets.UTF_8));
                int c1 = start(cust).statusCode(), c2 = start(nobody).statusCode();
                boolean inNow, custNow;
                synchronized (ls) { inNow = starts.containsKey(nobody); custNow = subs.containsKey(cust); }
                check("[B4] 沒有訂閱的 email 要驗證碼 → 200，記在 otpStarts；客戶記在 otpStartsSubs", c1 == 200 && c2 == 200 && inNow && custNow, c1 + "/" + c2 + " otpStarts=" + inNow + " otpStartsSubs=" + custNow);
                long t0 = System.currentTimeMillis(), gone = -1;
                while (System.currentTimeMillis() - t0 < 25_000) { // 這段時間不送任何請求
                    synchronized (ls) { if (!starts.containsKey(nobody)) { gone = System.currentTimeMillis() - t0; break; } }
                    Thread.sleep(250);
                }
                boolean custAfter; int left;
                synchronized (ls) { custAfter = subs.containsKey(cust); left = starts.size(); }
                check("[B4] 不送別的請求：期限（測試用 2 秒）過了之後，下一次清除（每 10 秒）就把它從 otpStarts 拿掉；客戶的紀錄還在",
                    gone >= 0 && gone <= 13_000 && custAfter && left == 0, "拿掉的時間 " + gone + " 毫秒（-1 是 25 秒內沒有拿掉），客戶還在=" + custAfter + "，otpStarts 剩 " + left + " 個");
            } finally { base = oldBase; adminBase = oldAdmin; }
        }
    }
}
