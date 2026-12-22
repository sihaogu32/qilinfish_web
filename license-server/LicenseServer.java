// Trunifact 的訂閱伺服器。規格在旁邊的 CompanyofOne repo（不在這個 repo）：design/features/subscription-install/spec.md（假付款模式）、
// design/features/paddle-checkout/spec.md（Paddle 模式）、design/features/paddle-live/spec.md（對外、正式環境、寄信、下載）。
// 只用 JDK，不加相依。執行：java LicenseServer.java [--mode fake|paddle] [--port 18080] [--data <資料夾>] [--ttl-seconds 86400] [--otp-seconds 600]
//   [--admin-port <port+2>]（管理請求只在這個埠，只綁 127.0.0.1）[--site-url https://qilinfish.com] [--public-url http://127.0.0.1:<port>]
//   [--release-url <目前發行的安裝檔網址>]（GET /download 轉到這裡；沒有就轉到 downloads/ 裡最新的檔案）
//   [--otp-min-gap-seconds 60] [--otp-max-per-hour 5] [--otp-starts-max 10000]（驗證碼請求的限速）[--log-max-bytes 52428800]（紀錄檔換檔的大小）
//   [--mail-from qilinfish@qilinfish.com] [--mail-api https://api.cloudflare.com/client/v4]（寄信）[--assets <說明頁截圖的資料夾，預設是旁邊的 assets/>]
//   Paddle 模式另外有：[--webhook-port <port+1>] [--paddle-config <paddle-sandbox.conf 或 paddle-live.conf>] [--paddle-api <依 API key 決定>]
//   [--start-per-minute 60] [--start-per-source 5] [--start-window-seconds 60]（POST /start 的限速）
//   Paddle 模式的密鑰只從環境變數讀：PADDLE_API_KEY、PADDLE_CLIENT_TOKEN、PADDLE_WEBHOOK_SECRET（不寫檔、不寫紀錄）。
//   PADDLE_API_KEY 開頭是 pdl_sdbx_ 接 sandbox，pdl_live_ 接正式環境（paddle-live F1）。
// 資料夾（預設是這個檔旁邊的 data/，不進版控）：
//   keys/server-private.pk8   私鑰（PKCS#8 DER），只留在伺服器
//   keys/server-public.b64    公鑰（X.509 SubjectPublicKeyInfo DER 的 base64，一行），打包時裝進安裝檔
//   subscriptions.tsv         訂閱
//   outbox/                   「寄出」的信（一封一個檔）
//   downloads/                安裝檔（Trunifact-*.exe）
//   server.log、server.log.1–.19     重要的紀錄（S6：啟用、換電腦、訂閱、付款通知、寄信、對帳、管理、啟動、警告）
//   requests.log、requests.log.1–.39 其他紀錄（每個請求、限速、查詢…，陌生人能大量觸發的行）
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.security.spec.ECGenParameterSpec;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class LicenseServer {
    static int port = 18080;
    static long ttlSeconds = 86400;      // 金鑰有效期 1 天（D5）
    static long otpSeconds = 600;        // 驗證碼 10 分鐘有效（行為 8）
    static final int OTP_TRIES = 5;      // 錯 5 次作廢（行為 8）
    static long otpMinGapSeconds = 60;   // 同一個 email 兩次請求驗證碼至少隔 60 秒（paddle-live D17）
    static int otpMaxPerHour = 5;        // 同一個 email 一小時最多 5 次（paddle-live D17）
    // 驗證碼請求的限速紀錄（S1）：email（小寫、去空白）→ 一小時內被接受的請求時間（毫秒）。
    // 客戶記在 otpStartsSubs，不設上限（數量不超過訂閱數）；其他 email 記在 otpStarts，最多 otpStartsMax 個，滿了丟最舊的
    static final Map<String, Deque<Long>> otpStarts = new LinkedHashMap<>(); // 依最後一次請求的先後排，最舊的在前
    static final Map<String, Deque<Long>> otpStartsSubs = new HashMap<>();
    static int otpStartsMax = 10_000;
    static long otpWindowMs = 3_600_000; // 驗證碼限速的「一小時」（S1）；也是沒有訂閱的 email 留在記憶體的最長時間（B4）。只有自測會改小

    static final int EMAIL_MAX = 254;     // email 最長 254 字（S1）
    // 請求內容的上限（S4）：主埠和管理埠的表單、JSON 只有幾百 bytes；Paddle 的通知是一個事件的 JSON。超過回 413
    static final int MAX_BODY = 16 * 1024, MAX_WEBHOOK_BODY = 1024 * 1024;
    static final String MAX_REQ_TIME = "sun.net.httpserver.maxReqTime";
    // 紀錄（S6）：一行最多 LOG_LINE_MAX 字；一個檔滿 logMaxBytes 就換檔，server.log 最多 20 個檔、requests.log 最多 40 個檔，再多就刪最舊的
    static final int LOG_LINE_MAX = 2000, SERVER_LOG_FILES = 20, REQUESTS_LOG_FILES = 40;
    static long logMaxBytes = 50L * 1024 * 1024;
    // 寄信（paddle-live 行為 5）：CF_ACCOUNT_ID 和 CF_EMAIL_API_TOKEN 都有才真的寄；少一個就寫成檔案
    static String mailFrom = "qilinfish@qilinfish.com", mailApi = "https://api.cloudflare.com/client/v4", cfAccount, cfToken;
    static Path assets; // 說明頁的截圖（預設是這個檔旁邊的 assets/）
    static Path data, keysDir, downloads, outbox, stateFile, logFile, requestsLog;
    static PrivateKey serverKey;
    static final SecureRandom rnd = new SecureRandom();

    static final Pattern FILE = Pattern.compile("[A-Za-z0-9._-]{1,100}");
    static final Pattern INSTALL = Pattern.compile("[0-9a-fA-F]{32}");
    static final Pattern EMAIL = Pattern.compile("[^\\s@]{1,64}@[^\\s@]{1,190}\\.[^\\s@]{1,20}");
    static final String LOWER = "abcdefghijkmnpqrstuvwxyz23456789", CODE = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";

    static final class Sub {
        String id, email, code, token, status, created, install, activatedAt, activatedBy, lastKeyAt;
        String paddle, version, scheduled; boolean mailed; // Paddle 模式：Paddle 訂閱編號、最後套用的 updated_at、排定的變更
        final List<String> replaced = new ArrayList<>();
        int keys;
    }
    /**
     * Paddle 模式的一筆結帳。完成頁用 token 打開。S5：付款了才存，付款前只在付款頁和完成頁的 token 裡：
     * 付款通知（或對帳）建立訂閱時，照 custom_data 的 order 建這一筆，email 是 Paddle 客戶資料的 email。
     */
    static final class Order { String id, token, email, created, sub; }
    static final Map<String, Order> orders = new LinkedHashMap<>();
    static boolean paddleMode = false;
    static int webhookPort = 0, adminPort = 0;
    static Path idsFile;
    static String paddleApi = null; // 沒給就依 API key 的環境決定
    static String siteUrl = "https://qilinfish.com", publicUrl = null;
    /** 目前發行的安裝檔網址（paddle-live D16、PL3）。null 時 /download 轉到本機 downloads/ 裡最新的檔案。 */
    static String releaseUrl = null;
    static final class Otp { String otp; long exp; int tries; boolean used; }

    static final Map<String, Sub> subs = new LinkedHashMap<>();
    static final Map<String, Otp> otps = new HashMap<>();
    static final Deque<String> keyLog = new ArrayDeque<>();

    public static void main(String[] a) throws Exception {
        // S4：收完一個請求（標頭和內容）最多 10 秒，超過 JDK 就關掉連線。單位是秒（JDK 21 的 ServerConfig、ServerImpl）。
        // 只算收請求的時間：內容收完之後處理多久都不會被切斷。要在建立任何 HttpServer 之前設；已經用 -D 設定的照用
        if (System.getProperty(MAX_REQ_TIME) == null) System.setProperty(MAX_REQ_TIME, "10");
        Path dataArg = null;
        for (int i = 0; i < a.length; i++) switch (a[i]) {
            case "--port" -> port = Integer.parseInt(a[++i]);
            case "--data" -> dataArg = Paths.get(a[++i]);
            case "--ttl-seconds" -> ttlSeconds = Long.parseLong(a[++i]);
            case "--otp-seconds" -> otpSeconds = Long.parseLong(a[++i]);
            case "--mode" -> { String m = a[++i]; if (!m.matches("fake|paddle")) throw new IllegalArgumentException("--mode 只能是 fake 或 paddle"); paddleMode = m.equals("paddle"); }
            case "--webhook-port" -> webhookPort = Integer.parseInt(a[++i]);
            case "--paddle-config" -> idsFile = Paths.get(a[++i]);
            case "--paddle-api" -> paddleApi = a[++i].replaceAll("/$", "");
            case "--admin-port" -> adminPort = Integer.parseInt(a[++i]);
            case "--site-url" -> siteUrl = url(a[++i], "--site-url");
            case "--public-url" -> publicUrl = url(a[++i], "--public-url");
            case "--otp-min-gap-seconds" -> otpMinGapSeconds = Long.parseLong(a[++i]);
            case "--otp-max-per-hour" -> otpMaxPerHour = Integer.parseInt(a[++i]);
            case "--otp-starts-max" -> otpStartsMax = Integer.parseInt(a[++i]);
            case "--log-max-bytes" -> logMaxBytes = Long.parseLong(a[++i]);
            case "--start-per-minute" -> Paddle.startPerMinute = Integer.parseInt(a[++i]);
            case "--start-per-source" -> Paddle.startPerSource = Integer.parseInt(a[++i]);
            case "--start-window-seconds" -> Paddle.startWindowMs = Long.parseLong(a[++i]) * 1000;
            case "--mail-from" -> { mailFrom = a[++i].trim(); if (!EMAIL.matcher(mailFrom).matches()) throw new IllegalArgumentException("--mail-from 不是 email：" + mailFrom); }
            case "--mail-api" -> mailApi = url(a[++i], "--mail-api");
            case "--assets" -> assets = Paths.get(a[++i]);
            case "--release-url" -> releaseUrl = url(a[++i], "--release-url");
            default -> throw new IllegalArgumentException("不認得的參數：" + a[i]);
        }
        if (webhookPort == 0) webhookPort = port + 1;
        if (adminPort == 0) adminPort = port + 2;
        if (publicUrl == null) publicUrl = "http://127.0.0.1:" + port;
        assets = (assets != null ? assets : sourceDir().resolve("assets")).toAbsolutePath().normalize();
        cfAccount = System.getenv("CF_ACCOUNT_ID"); cfToken = System.getenv("CF_EMAIL_API_TOKEN");
        if (cfAccount != null && cfAccount.isBlank()) cfAccount = null;
        if (cfToken != null && cfToken.isBlank()) cfToken = null;
        data = (dataArg != null ? dataArg : sourceDir().resolve("data")).toAbsolutePath().normalize();
        keysDir = data.resolve("keys"); downloads = data.resolve("downloads"); outbox = data.resolve("outbox");
        stateFile = data.resolve("subscriptions.tsv"); logFile = data.resolve("server.log"); requestsLog = data.resolve("requests.log");
        for (Path p : List.of(data, keysDir, downloads, outbox)) Files.createDirectories(p);
        loadServerKey();
        load();
        otpSweeper.scheduleAtFixedRate(LicenseServer::sweepOtpStarts, 10, 10, java.util.concurrent.TimeUnit.SECONDS); // B4：每 10 秒清掉一小時沒有再請求的非客戶 email
        if (paddleMode) Paddle.init(); // 讀設定和密鑰、開通知的埠、啟動時對帳（paddle-checkout 行為 16）
        HttpServer s = HttpServer.create(new InetSocketAddress("127.0.0.1", port), 50);
        s.setExecutor(Executors.newFixedThreadPool(8));
        s.createContext("/", LicenseServer::handle);
        s.createContext("/admin/", LicenseServer::notFound); // 管理請求不走主埠（paddle-live D13）
        // 管理埠：只綁 127.0.0.1，只開 /admin/。先開管理埠再開主埠，主埠回應時管理埠一定已經在聽
        HttpServer adm = HttpServer.create(new InetSocketAddress("127.0.0.1", adminPort), 10);
        adm.setExecutor(Executors.newFixedThreadPool(2));
        adm.createContext("/", LicenseServer::notFound);
        adm.createContext("/admin/", LicenseServer::handleAdmin);
        adm.start();
        s.start();
        log("START mode=" + (paddleMode ? "paddle env=" + Paddle.env + " webhook-port=" + webhookPort : "fake") + " port=" + port + " admin-port=" + adminPort
            + " public-url=" + publicUrl + " site-url=" + siteUrl + " release-url=" + (releaseUrl == null ? "(local downloads/)" : releaseUrl) + " mail=" + (mailReal() ? "cloudflare api=" + mailApi + " from=" + mailFrom : "file")
            + " otp-limit=" + otpMinGapSeconds + "s/" + otpMaxPerHour + "ph otp-starts-max=" + otpStartsMax + " max-req-time=" + System.getProperty(MAX_REQ_TIME) + "s log-max-bytes=" + logMaxBytes + " assets=" + (Files.isDirectory(assets) ? assets : assets + " (missing)") + " ttl=" + ttlSeconds + "s otp=" + otpSeconds + "s pid=" + ProcessHandle.current().pid() + " data=" + data);
    }
    static void notFound(HttpExchange ex) throws IOException { if (body(ex, MAX_BODY) == null) { tooLarge(ex); return; } ex.sendResponseHeaders(404, -1); ex.close(); }
    /** 讀請求內容，最多 max bytes（S4）。宣告的 Content-Length 或實際讀到的超過 max 就回 null（呼叫的地方回 413），不整個讀進記憶體。 */
    static byte[] body(HttpExchange ex, int max) throws IOException {
        String cl = ex.getRequestHeaders().getFirst("Content-Length");
        try { if (cl != null && Long.parseLong(cl.trim()) > max) return null; } catch (NumberFormatException e) { /* 看實際讀到的長度 */ }
        byte[] b = ex.getRequestBody().readNBytes(max + 1);
        return b.length > max ? null : b;
    }
    static void tooLarge(HttpExchange ex) throws IOException { log("TOO-LARGE " + ex.getRequestMethod() + " " + ex.getRequestURI().getPath()); ex.sendResponseHeaders(413, -1); ex.close(); }
    /** 網址參數：http 或 https 開頭，去掉結尾的 /。 */
    static String url(String v, String name) {
        if (!v.matches("https?://[^\\s\"'<>]+")) throw new IllegalArgumentException(name + " 要是 http:// 或 https:// 開頭的網址：" + v);
        return v.replaceAll("/+$", "");
    }

    /** 這個 .java 檔所在的資料夾（單檔執行時 JDK 設 jdk.launcher.sourcefile；沒有就用目前資料夾）。 */
    static Path sourceDir() {
        String src = System.getProperty("jdk.launcher.sourcefile");
        if (src != null) return Paths.get(src).toAbsolutePath().getParent();
        return Paths.get("").toAbsolutePath();
    }

    /**
     * 寫一行紀錄（S6）。重要的事寫 server.log，其他寫 requests.log（important()）。一件事一定只有一行（logLine()）。
     * 寫之前，這個檔加上這一行會超過 logMaxBytes 就先換檔（rotateLog()）。容器的 stdout 照樣印每一行（compose 另外限制大小）。
     */
    static synchronized void log(String m) {
        String line = logLine(Instant.now() + " ", m) + "\n";
        System.out.print(line);
        if (logFile == null) return;
        Path f = important(m) ? logFile : requestsLog;
        byte[] b = line.getBytes(StandardCharsets.UTF_8);
        try {
            long size = Files.exists(f) ? Files.size(f) : 0;
            if (size > 0 && size + b.length > logMaxBytes) rotateLog(f, f == logFile ? SERVER_LOG_FILES : REQUESTS_LOG_FILES);
        } catch (IOException e) { /* 換不了檔：這一行照樣寫進原來的檔，下一行再試 */ }
        try { Files.write(f, b, StandardOpenOption.CREATE, StandardOpenOption.APPEND); } catch (IOException e) { /* 紀錄寫不進去不擋請求 */ }
    }
    /**
     * 寫進 server.log 的事（S6）：啟用、換電腦、訂閱、付款通知、寄信、對帳、管理、啟動、警告。用紀錄的第一個字判斷。
     * 其他（每個請求、驗證碼和授權碼打錯、限速、查 Paddle、下載、說明頁、處理請求時的錯誤 ERR…）寫進 requests.log：陌生人能大量觸發的行都在那裡，
     * 擠不掉 server.log 裡的啟用和付款紀錄。
     */
    static boolean important(String m) {
        int sp = m.indexOf(' ');
        String k = sp < 0 ? m : m.substring(0, sp);
        return switch (k) {
            case "ACTIVATE", "REPLACED", "UNBIND",                 // 啟用、換電腦
                 "PAY", "PADDLE-SUB", "EVENT", "WEBHOOK-ERR",      // 訂閱、付款通知
                 "MAIL", "MAIL-ERR",                               // 寄信
                 "SYNC", "SYNC-ERR",                               // 對帳
                 "ADMIN", "ADMIN-REQ",                             // 管理
                 "LOAD", "KEYPAIR", "KEYFILE", "PADDLE",           // 啟動
                 "WARNING" -> true;                                // 警告
            case "START" -> m.startsWith("START mode=");           // 啟動（START-THROTTLED 是別的字）
            case "WEBHOOK" -> m.startsWith("WEBHOOK slow");        // 付款通知處理得慢；WEBHOOK reject（驗簽失敗）陌生人也送得出來
            default -> false;
        };
    }
    /**
     * 一行紀錄（S6）：換行和其他控制字元寫成看得見的 \\n、\\r、\\uXXXX（tab 照留），一件事一定只有一行，不能偽造下一行。
     * 整行（含時間）最多 LOG_LINE_MAX 字；超過就截掉，最後寫「…(cut, 原本幾字 chars)」。
     */
    static String logLine(String prefix, String m) {
        StringBuilder b = new StringBuilder(prefix);
        for (int i = 0; i < m.length() && b.length() <= LOG_LINE_MAX; i++) {
            char c = m.charAt(i);
            if (c == '\n') b.append("\\n");
            else if (c == '\r') b.append("\\r");
            else if ((c < 0x20 && c != '\t') || (c >= 0x7F && c < 0xA0) || c == 0x2028 || c == 0x2029) b.append(String.format("\\u%04x", (int) c));
            else b.append(c);
        }
        if (b.length() <= LOG_LINE_MAX) return b.toString();
        String tail = "…(cut, " + m.length() + " chars)";
        int keep = LOG_LINE_MAX - tail.length();
        if (Character.isHighSurrogate(b.charAt(keep - 1))) keep--;
        b.setLength(keep);
        return b.append(tail).toString();
    }
    /** 換檔（S6）：刪掉最舊的 <檔名>.<files-1>，其他往後挪一號，<檔名> → <檔名>.1。下一行寫進新的 <檔名>。 */
    static void rotateLog(Path f, int files) throws IOException {
        String n = f.getFileName().toString();
        Files.deleteIfExists(f.resolveSibling(n + "." + (files - 1)));
        for (int i = files - 1; i >= 2; i--) {
            Path from = f.resolveSibling(n + "." + (i - 1));
            if (Files.exists(from)) Files.move(from, f.resolveSibling(n + "." + i), StandardCopyOption.REPLACE_EXISTING);
        }
        Files.move(f, f.resolveSibling(n + ".1"), StandardCopyOption.REPLACE_EXISTING);
    }

    // ---------- 金鑰對（D4）：第一次啟動產生 secp521r1，之後只讀，不重新產生 ----------
    static void loadServerKey() throws Exception {
        Path pk = keysDir.resolve("server-private.pk8"), pub = keysDir.resolve("server-public.b64");
        if (!Files.exists(pk)) {
            KeyPairGenerator g = KeyPairGenerator.getInstance("EC");
            g.initialize(new ECGenParameterSpec("secp521r1"), rnd);
            KeyPair kp = g.generateKeyPair();
            if (posix(pk)) { // 一建立就是 600，不留 644 的空檔
                Files.createFile(pk, java.nio.file.attribute.PosixFilePermissions.asFileAttribute(java.nio.file.attribute.PosixFilePermissions.fromString("rw-------")));
                Files.write(pk, kp.getPrivate().getEncoded(), StandardOpenOption.TRUNCATE_EXISTING);
            } else Files.write(pk, kp.getPrivate().getEncoded(), StandardOpenOption.CREATE_NEW);
            Files.writeString(pub, Base64.getEncoder().encodeToString(kp.getPublic().getEncoded()), StandardCharsets.US_ASCII);
            log("KEYPAIR generated " + pub);
        } else if (!Files.exists(pub)) {
            throw new IllegalStateException("有私鑰但沒有公鑰檔：" + pub);
        }
        ownerOnly(pk);
        serverKey = KeyFactory.getInstance("EC").generatePrivate(new PKCS8EncodedKeySpec(Files.readAllBytes(pk)));
    }

    /** 檔案系統支不支援 POSIX 權限（Linux 容器支援，Windows 的 NTFS 不支援）。 */
    static boolean posix(Path p) {
        try { return Files.getFileStore(p.toAbsolutePath().getParent()).supportsFileAttributeView(java.nio.file.attribute.PosixFileAttributeView.class); }
        catch (Exception e) { return false; }
    }
    /** 私鑰檔只有擁有者可讀寫（600）。新建和已經存在的都設一次；不支援 POSIX 權限就略過，失敗只寫紀錄，不中斷啟動。 */
    static void ownerOnly(Path pk) {
        if (!posix(pk)) { log("KEYFILE perms skipped (no POSIX permissions on this file system)"); return; }
        try {
            Files.setPosixFilePermissions(pk, java.nio.file.attribute.PosixFilePermissions.fromString("rw-------"));
            log("KEYFILE perms=600 " + pk.getFileName());
        } catch (Exception e) { log("KEYFILE perms failed " + e.getClass().getSimpleName() + ": " + e.getMessage()); }
    }

    static String b64u(byte[] b) { return Base64.getUrlEncoder().withoutPadding().encodeToString(b); }

    /** 金鑰：JWS compact，標頭 {"alg":"ES512"}，簽章 132 bytes 的 R‖S。 */
    static String signKey(Sub s) throws Exception {
        long now = Instant.now().getEpochSecond();
        String header = "{\"alg\":\"ES512\"}";
        String payload = "{\"sub\":\"" + s.id + "\",\"install\":\"" + s.install + "\",\"plan\":\"early-access\",\"iat\":" + now + ",\"exp\":" + (now + ttlSeconds) + "}";
        String input = b64u(header.getBytes(StandardCharsets.UTF_8)) + "." + b64u(payload.getBytes(StandardCharsets.UTF_8));
        Signature sig = Signature.getInstance("SHA512withECDSAinP1363Format");
        sig.initSign(serverKey);
        sig.update(input.getBytes(StandardCharsets.US_ASCII));
        return input + "." + b64u(sig.sign());
    }

    // ---------- 存檔：訂閱寫 subscriptions.tsv；驗證碼只放記憶體 ----------
    static synchronized void save() {
        StringBuilder b = new StringBuilder();
        for (Sub x : subs.values()) b.append(String.join("\t", x.id, x.email, x.code, x.token, x.status, x.created, n(x.install), n(x.activatedAt), n(x.activatedBy),
            x.replaced.isEmpty() ? "-" : String.join(",", x.replaced), String.valueOf(x.keys), n(x.lastKeyAt),
            n(x.paddle), n(x.version), n(x.scheduled), x.mailed ? "1" : "0")).append('\n');
        StringBuilder o = new StringBuilder();
        for (Order x : orders.values()) o.append(String.join("\t", x.id, x.token, x.email, x.created, n(x.sub))).append('\n');
        try {
            writeAtomic(stateFile, b.toString());
            if (paddleMode) writeAtomic(data.resolve("orders.tsv"), o.toString());
        } catch (IOException e) { throw new UncheckedIOException(e); }
    }
    static void writeAtomic(Path f, String content) throws IOException {
        Path tmp = f.resolveSibling(f.getFileName() + ".tmp");
        Files.writeString(tmp, content, StandardCharsets.UTF_8);
        Files.move(tmp, f, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }
    static String n(String s) { return s == null ? "-" : s; }
    static String un(String s) { return "-".equals(s) ? null : s; }
    static void load() throws IOException {
        if (Files.exists(stateFile)) for (String l : Files.readAllLines(stateFile, StandardCharsets.UTF_8)) {
            if (l.isBlank()) continue;
            String[] f = l.split("\t");
            Sub s = new Sub();
            s.id = f[0]; s.email = f[1]; s.code = f[2]; s.token = f[3]; s.status = f[4]; s.created = f[5];
            s.install = un(f[6]); s.activatedAt = un(f[7]); s.activatedBy = un(f[8]);
            if (un(f[9]) != null) s.replaced.addAll(List.of(f[9].split(",")));
            s.keys = Integer.parseInt(f[10]); s.lastKeyAt = un(f[11]);
            if (f.length > 15) { s.paddle = un(f[12]); s.version = un(f[13]); s.scheduled = un(f[14]); s.mailed = f[15].equals("1"); }
            subs.put(s.id, s);
        }
        Path of = data.resolve("orders.tsv");
        int unpaid = 0;
        if (Files.exists(of)) for (String l : Files.readAllLines(of, StandardCharsets.UTF_8)) {
            if (l.isBlank()) continue;
            String[] f = l.split("\t");
            Order o = new Order(); o.id = f[0]; o.token = f[1]; o.email = f[2]; o.created = f[3]; o.sub = un(f[4]);
            if (o.sub == null) { unpaid++; continue; } // S5 以前存的、沒有付款的結帳：不再保存沒付款的人的 email，下一次存檔時就不在了
            orders.put(o.id, o);
        }
        log("LOAD subscriptions=" + subs.size() + " orders=" + orders.size() + (unpaid > 0 ? " dropped-unpaid-orders=" + unpaid : ""));
    }

    static String rid(int n, String alphabet) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < n; i++) b.append(alphabet.charAt(rnd.nextInt(alphabet.length())));
        return b.toString();
    }

    // ---------- 語言（subscription-english D1、D2）：/en 開頭的請求是英文，其他一律中文 ----------
    /** 這個請求是不是英文頁。每個請求在 handle() 一開始設定；webhook 和寄信的執行緒不用它（信一律英文，D6）。 */
    static final ThreadLocal<Boolean> EN = ThreadLocal.withInitial(() -> false);
    static boolean en() { return EN.get(); }
    /** 中文頁用 zh，英文頁用 en。 */
    static String t(String zh, String en) { return en() ? en : zh; }
    /** 站內路徑：英文頁前面加 /en。 */
    static String P(String p) { return en() ? "/en" + p : p; }
    /**
     * 切換語言的連結要連到的頁（行為 4）：GET 是去掉 /en 之後的路徑加原來的查詢字串；
     * 用表單送出才到的頁（POST）沒有可以再打開的網址，連到填 email 的 /checkout。
     */
    static final ThreadLocal<String> HERE = ThreadLocal.withInitial(() -> "/");

    // ---------- HTTP ----------
    static void handle(HttpExchange ex) throws IOException {
        String path = ex.getRequestURI().getPath(), method = ex.getRequestMethod();
        EN.set(path.equals("/en") || path.startsWith("/en/"));
        if (en()) { path = path.substring(3); if (path.isEmpty()) path = "/"; }
        // HEAD（subscribe-page-demo 行為 7、F1）：只有白名單上的公開頁面和圖片當成 GET 處理（同樣的狀態碼和標頭，沒有內容，見 out()）；其他路徑的 HEAD 照舊 404
        if (method.equals("HEAD") && HEAD_OK.matcher(path).matches()) method = "GET";
        String rq = ex.getRequestURI().getRawQuery();
        HERE.set(method.equals("POST") ? "/checkout" : path + (rq == null ? "" : "?" + rq));
        Map<String, String> q = parse(ex.getRequestURI().getRawQuery());
        byte[] raw = body(ex, MAX_BODY); // S4：每一種請求都先讀完內容（讀完之後，處理多久都不算進 10 秒）
        if (raw == null) { tooLarge(ex); return; }
        String body = method.equals("POST") ? new String(raw, StandardCharsets.UTF_8) : "";
        String ct = ex.getRequestHeaders().getFirst("Content-Type");
        if (ct != null && ct.startsWith("application/x-www-form-urlencoded")) q.putAll(parse(body));
        log("REQ " + ex.getRequestMethod() + " " + (path.startsWith("/thanks") ? ex.getRequestURI().getPath() + "?t=…" : ex.getRequestURI().toString().replaceAll("(?i)email=[^&]*", "email=…"))); // S5：網址上的 email 不寫
        if (en() && path.startsWith("/api/")) { json(ex, 404, "{\"error\":\"not-found\"}"); return; } // 啟用用的 JSON API 只在原來的路徑
        try {
            if (method.equals("GET") && path.equals("/download/help")) { html(ex, 200, pageHelp()); return; }
            if (method.equals("GET") && path.startsWith("/download/help/")) { helpImage(ex, path.substring("/download/help/".length())); return; }
            if (method.equals("GET") && path.startsWith("/about/")) { aboutImage(ex, path.substring("/about/".length())); return; }
            if (method.equals("GET") && path.equals("/download")) { downloadLatest(ex); return; }
            if (method.equals("GET") && path.startsWith("/download/")) { download(ex, path.substring("/download/".length())); return; }
            switch (method + " " + path) {
                case "GET /" -> redirect(ex, P("/subscribe"));
                case "GET /subscribe" -> html(ex, 200, pageSubscribe());
                case "GET /checkout" -> html(ex, 200, paddleMode ? Paddle.pageEmail(null, null) : pageCheckout(null));
                case "GET /pay" -> { if (paddleMode) html(ex, 200, Paddle.pageDefaultPay(q.get("_ptxn"))); else html(ex, 404, pageNotFound(true)); }
                case "POST /pay" -> { if (paddleMode) html(ex, 404, pageNotFound(false)); else pay(ex, q.get("email")); }
                case "POST /start" -> { if (paddleMode) Paddle.start(ex, q.get("email")); else redirect(ex, P("/checkout")); }
                case "GET /thanks" -> { if (paddleMode) Paddle.thanks(ex, q.get("t")); else thanks(ex, q.get("t")); }
                case "GET /thanks/status" -> { if (paddleMode) Paddle.thanksStatus(ex, q.get("t")); else json(ex, 404, "{\"error\":\"not-found\"}"); }
                case "GET /billing" -> billing(ex);
                case "POST /api/activate/code" -> activateCode(ex, body);
                case "POST /api/activate/email/start" -> emailStart(ex, body);
                case "POST /api/activate/email/finish" -> emailFinish(ex, body);
                case "POST /api/key" -> apiKey(ex, body);
                default -> {
                    if (path.startsWith("/api/")) json(ex, 404, "{\"error\":\"not-found\"}");
                    else html(ex, 404, pageNotFound(true));
                }
            }
        } catch (Exception e) {
            log("ERR " + e);
            text(ex, 500, t("伺服器錯誤：", "Server error: ") + e);
        }
    }
    /** 「找不到這一頁」。back：要不要附回訂閱頁的連結。 */
    static String pageNotFound(boolean back) {
        return shell(t("找不到這一頁", "Page not found"), t("<h1 class=bad>找不到這一頁</h1>", "<h1 class=bad>Page not found</h1>")
            + (back ? "<p><a href='" + P("/subscribe") + "'>" + t("回訂閱頁", "Back to the subscription page") + "</a></p>" : ""));
    }

    /**
     * L5：管理請求只收本機工具直接送的。Host 要是 127.0.0.1:<管理埠> 或 localhost:<管理埠>（擋 DNS rebinding）；
     * 帶 Origin、或 Sec-Fetch-Site 是 cross-site／same-site 的（瀏覽器裡的網頁送的）一律不收。
     */
    static boolean adminDirect(HttpExchange ex) {
        var h = ex.getRequestHeaders();
        String host = h.getFirst("Host"), site = h.getFirst("Sec-Fetch-Site");
        boolean hostOk = host != null && (host.equalsIgnoreCase("127.0.0.1:" + adminPort) || host.equalsIgnoreCase("localhost:" + adminPort));
        return hostOk && !h.containsKey("Origin") && !"cross-site".equalsIgnoreCase(site) && !"same-site".equalsIgnoreCase(site);
    }
    /** 管理請求：只在管理埠（只綁 127.0.0.1）。主埠的路由表裡沒有這些路徑。 */
    static void handleAdmin(HttpExchange ex) throws IOException {
        String path = ex.getRequestURI().getPath(), method = ex.getRequestMethod();
        Map<String, String> q = parse(ex.getRequestURI().getRawQuery());
        if (body(ex, MAX_BODY) == null) { tooLarge(ex); return; } // S4
        if (!adminDirect(ex)) { log("ADMIN-DENY " + method + " " + path); json(ex, 403, "{\"error\":\"forbidden\"}"); return; } // L5
        log("ADMIN-REQ " + method + " " + path);
        try {
            switch (method + " " + path) {
                case "POST /admin/paddle/cancel" -> Paddle.adminCancel(ex, q.get("sub"), q.get("when"));
                case "POST /admin/paddle/sync" -> Paddle.adminSync(ex);
                case "GET /admin/paddle/precheck" -> Paddle.adminPrecheck(ex, q.get("email"));
                case "POST /admin/ttl" -> adminTtl(ex, q.get("seconds"));
                case "POST /admin/status" -> adminStatus(ex, q.get("sub"), q.get("status"));
                case "GET /admin/state" -> json(ex, 200, state());
                case "GET /admin/outbox/latest" -> outboxLatest(ex, q.get("kind"));
                default -> json(ex, 404, "{\"error\":\"not-found\"}");
            }
        } catch (Exception e) {
            log("ERR " + e);
            text(ex, 500, "伺服器錯誤：" + e);
        }
    }

    // ---------- 寄信（paddle-live 行為 5）：有 Cloudflare 的設定就經 Email Sending 寄出；沒有就寫成檔案 ----------
    static boolean mailReal() { return cfAccount != null && cfToken != null; }
    static final java.net.http.HttpClient mailHttp = java.net.http.HttpClient.newBuilder().connectTimeout(java.time.Duration.ofSeconds(10)).build();
    /** 真的寄信在這個執行緒依序做：寄信慢或失敗都不擋請求，也不擋授權碼的產生。 */
    static final java.util.concurrent.ExecutorService mailer = Executors.newSingleThreadExecutor(r -> { Thread t = new Thread(r, "mailer"); t.setDaemon(true); return t; });

    static void writeMail(String kind, String to, String subject, String body) throws IOException {
        if (!mailReal()) { mailFile(kind, to, subject, body); return; }
        mailer.submit(() -> {
            try { sendCloudflare(kind, to, subject, body); }
            catch (Exception e) {
                log("MAIL-ERR " + kind + " to=" + to + " " + e.getMessage());
                try { mailFile(kind + "-failed", to, subject, body); } catch (IOException x) { log("MAIL-ERR could not save failed mail " + x); }
            }
        });
    }
    static synchronized void mailFile(String kind, String to, String subject, String body) throws IOException {
        long t = System.currentTimeMillis();
        Path f = outbox.resolve(t + "-" + kind + ".txt");
        while (Files.exists(f)) f = outbox.resolve((++t) + "-" + kind + ".txt");
        Files.writeString(f, "To: " + to + "\nSubject: " + subject + "\n\n" + body + "\n", StandardCharsets.UTF_8);
        log("MAIL " + kind + " to=" + to + " file=" + f.getFileName());
    }
    /**
     * Cloudflare Email Sending REST API（官方文件 email-service/api/send-emails/rest-api，2026-12-09 讀）：
     * POST {api}/accounts/{account_id}/email/sending/send，Authorization: Bearer <token>，JSON：from、to、subject、text（text 或 html 至少一個）。
     * 成功回 {"success":true,"result":{"message_id",…}}；失敗回 {"success":false,"errors":[{"code","message"}]}。
     * 紀錄只寫狀態碼和錯誤訊息，不寫 token。
     */
    static void sendCloudflare(String kind, String to, String subject, String body) throws Exception {
        String json = "{\"from\":" + jq(mailFrom) + ",\"to\":" + jq(to) + ",\"subject\":" + jq(subject) + ",\"text\":" + jq(body + "\n") + "}";
        var req = java.net.http.HttpRequest.newBuilder(java.net.URI.create(mailApi + "/accounts/" + java.net.URLEncoder.encode(cfAccount, StandardCharsets.UTF_8) + "/email/sending/send"))
            .timeout(java.time.Duration.ofSeconds(20)).header("Authorization", "Bearer " + cfToken).header("Content-Type", "application/json")
            .POST(java.net.http.HttpRequest.BodyPublishers.ofString(json, StandardCharsets.UTF_8)).build();
        long t0 = System.nanoTime();
        var r = mailHttp.send(req, java.net.http.HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        long ms = (System.nanoTime() - t0) / 1_000_000;
        Object parsed = null;
        try { parsed = Json.parse(r.body()); } catch (RuntimeException e) { /* 不是 JSON */ }
        boolean ok = r.statusCode() / 100 == 2 && parsed instanceof Map<?, ?> m && Boolean.TRUE.equals(m.get("success"));
        if (!ok) {
            String errs = parsed == null ? "(not json)" : String.valueOf(Paddle.get(parsed, "errors"));
            throw new IOException("cloudflare -> " + r.statusCode() + " " + errs.substring(0, Math.min(200, errs.length())) + " " + ms + "ms");
        }
        log("MAIL " + kind + " to=" + to + " sent message_id=" + Paddle.get(parsed, "result", "message_id") + " " + ms + "ms");
    }
    /** JSON 字串。 */
    static String jq(String s) {
        StringBuilder b = new StringBuilder("\"");
        for (char c : s.toCharArray()) {
            switch (c) {
                case '"' -> b.append("\\\""); case '\\' -> b.append("\\\\"); case '\n' -> b.append("\\n"); case '\r' -> b.append("\\r"); case '\t' -> b.append("\\t");
                default -> { if (c < 0x20) b.append(String.format("\\u%04x", (int) c)); else b.append(c); }
            }
        }
        return b.append('"').toString();
    }

    // ---------- 購買 ----------
    static void pay(HttpExchange ex, String email) throws IOException {
        if (email == null || !EMAIL.matcher(email.trim()).matches()) { html(ex, 400, pageCheckout(t("請填一個有效的 email。", "Enter a valid email address."))); return; }
        Sub s = new Sub();
        synchronized (LicenseServer.class) {
            do { s.id = "sub_" + rid(10, LOWER); } while (subs.containsKey(s.id));
            s.email = email.trim(); s.status = "active"; s.created = Instant.now().toString();
            do { s.code = "TRUN-" + rid(4, CODE) + "-" + rid(4, CODE) + "-" + rid(4, CODE); } while (subByCode(s.code) != null);
            byte[] t = new byte[24]; rnd.nextBytes(t); s.token = b64u(t); // 付款完成頁網址用的 token（192 位元），只知道訂閱編號打不開
            subs.put(s.id, s); save();
        }
        log("PAY sub=" + s.id + " email=" + s.email);
        mailCode(s);
        redirect(ex, P("/thanks") + "?t=" + s.token);
    }
    /**
     * 授權碼信：固定的下載連結和說明頁連結（paddle-live 行為 6、9，F7：信裡寫文字步驟，截圖在說明頁）。
     * 一律英文（subscription-english D6），說明頁連到英文版；伺服器不存買家的語言（D8）。
     */
    static void mailCode(Sub s) throws IOException {
        writeMail("code", s.email, "Your Trunifact license code",
            "Thank you for subscribing to Trunifact Early Access.\n\nLicense code: " + s.code
            + "\n\nDownload the installer: " + publicUrl + "/download"
            + "\n\nThe installer does not have a digital signature yet, so your browser blocks the file at first. Follow these steps to keep the file:"
            + "\n- Edge: In the Downloads panel, select \"…\" (More actions) > \"Keep\", then select the arrow next to \"Delete\" > \"Keep anyway\"."
            + "\n- Chrome: Select the Downloads icon on the toolbar, select the file, then select \"Download suspicious file\"."
            + "\nWhen you run the installer, if Windows shows \"Windows protected your PC\", select \"More info\", then select \"Run anyway\"."
            + "\nHelp with screenshots: " + publicUrl + "/en/download/help"
            + "\n\nAfter installation, open Trunifact and paste your license code to activate it. You can also enter this email in Trunifact and activate with the 8-character verification code that we email to you.");
    }
    static Sub subByCode(String code) { for (Sub s : subs.values()) if (s.code.equals(code)) return s; return null; }
    /** 假付款模式：這個 email 最後一份訂閱。Paddle 模式：這個 email 唯一一份不是 canceled 的訂閱；沒有就回最後一份（讓啟用回 subscription-canceled）。 */
    static Sub subByEmail(String email) {
        Sub last = null, valid = null;
        String e = canon(email);
        for (Sub s : subs.values()) if (canon(s.email).equals(e)) { last = s; if (!s.status.equals("canceled")) valid = s; }
        return paddleMode && valid != null ? valid : last;
    }
    /**
     * email 的統一寫法（S2）：去空白、Locale.ROOT 小寫。找訂閱、限速、比對都用它，不用 equalsIgnoreCase：
     * equalsIgnoreCase 把 ı（U+0131）當成 i、ſ（U+017F）當成 s，小寫不會；兩邊不一致時，同一份訂閱可以用很多種寫法各拿一份限速。
     * K（U+212A，Kelvin 符號）小寫後就是 k，和原來的寫法共用同一份限速。
     */
    static String canon(String email) { return email.trim().toLowerCase(Locale.ROOT); }
    static Sub subByToken(String t) {
        if (t == null || t.isEmpty()) return null;
        for (Sub s : subs.values()) if (MessageDigest.isEqual(s.token.getBytes(StandardCharsets.US_ASCII), t.getBytes(StandardCharsets.US_ASCII))) return s;
        return null;
    }
    static Sub subByInstall(String i) { for (Sub s : subs.values()) if (i.equals(s.install)) return s; return null; }
    static Sub subReplacing(String i) { for (Sub s : subs.values()) if (s.replaced.contains(i)) return s; return null; }

    /** 更新付款方式（paddle-checkout 介面、F1）：Paddle 模式轉到 customer portal 的登入頁（通用連結，不帶 token）；假付款模式轉到訂閱頁。 */
    static void billing(HttpExchange ex) throws IOException {
        if (!paddleMode) { redirect(ex, 302, P("/subscribe")); return; }
        if (Paddle.portalUrl == null || Paddle.portalUrl.isBlank()) {
            html(ex, 503, shell(t("付款方式的管理頁", "Payment method"), t("<h1 class=bad>付款方式的管理頁還沒設定</h1><p>請稍後再試。</p>",
                "<h1 class=bad>The payment method page is not set up yet</h1><p>Try again later.</p>"))); return;
        }
        redirect(ex, 302, Paddle.portalUrl);
    }

    static void thanks(HttpExchange ex, String t) throws IOException {
        Sub s;
        synchronized (LicenseServer.class) { s = subByToken(t); }
        if (s == null) { html(ex, 404, shell(t("找不到這筆訂閱", "Subscription not found"), t("<h1 class=bad>找不到這筆訂閱</h1><p>網址不完整或不正確。授權碼也寄到你的 email 了。</p>",
            "<h1 class=bad>Subscription not found</h1><p>The link is incomplete or incorrect. Your license code was also sent to your email.</p>"))); return; }
        html(ex, 200, pageThanks(s));
    }

    /** downloads/ 裡最新的 Trunifact-*.exe；沒有就回 null。 */
    static String installerName() {
        try (var st = Files.list(downloads)) {
            return st.filter(Files::isRegularFile).map(p -> p.getFileName().toString())
                .filter(n -> n.startsWith("Trunifact") && n.toLowerCase().endsWith(".exe") && FILE.matcher(n).matches())
                .max(Comparator.comparing(n -> downloads.resolve(n).toFile().lastModified())).orElse(null);
        } catch (IOException e) { return null; }
    }

    /**
     * GET /download：信和付款完成頁的固定連結（paddle-live 行為 9、D16）。給了 --release-url 就 302 到那裡；
     * 沒有就 302 到本機 downloads/ 裡最新的安裝檔；兩者都沒有回 404 頁。不讓瀏覽器或中間的快取記住轉址，換版後連結馬上指到新檔。
     */
    static void downloadLatest(HttpExchange ex) throws IOException {
        String to = releaseUrl;
        if (to == null) { String n = installerName(); to = n == null ? null : "/download/" + n; }
        if (to == null) { log("DOWNLOAD-REDIRECT missing"); html(ex, 404, shell(t("找不到安裝檔", "Installer not found"), t("<h1 class=bad>找不到安裝檔</h1><p>安裝檔還沒放上來，請稍後再試。</p>",
            "<h1 class=bad>Installer not found</h1><p>The installer is not available yet. Try again later.</p>"))); return; }
        log("DOWNLOAD-REDIRECT " + to);
        ex.getResponseHeaders().add("Cache-Control", "no-store");
        redirect(ex, 302, to);
    }
    static void download(HttpExchange ex, String name) throws IOException {
        Path f = FILE.matcher(name).matches() ? downloads.resolve(name) : null;
        if (f == null || !Files.isRegularFile(f)) { log("DOWNLOAD missing " + name); html(ex, 404, shell(t("找不到安裝檔", "Installer not found"), t("<h1 class=bad>找不到安裝檔</h1><p>伺服器上還沒有這個安裝檔。</p>",
            "<h1 class=bad>Installer not found</h1><p>This installer is not on the server.</p>"))); return; }
        long len = Files.size(f);
        log("DOWNLOAD " + name + " bytes=" + len);
        ex.getResponseHeaders().add("Content-Type", "application/octet-stream");
        ex.getResponseHeaders().add("Content-Disposition", "attachment; filename=\"" + name + "\"");
        ex.getResponseHeaders().add("Cache-Control", "no-store");
        ex.sendResponseHeaders(200, len);
        try (OutputStream o = ex.getResponseBody()) { Files.copy(f, o); }
    }

    // ---------- 說明頁：怎麼通過瀏覽器對未簽章安裝檔的警告（paddle-live 行為 6、F7、D12） ----------
    // 截圖：assets/ 裡的 PNG（2026-12-08 實測裁切，Windows 11 繁中介面的 Edge 和 Chrome）。
    // assets/ 或某一張圖不見時：說明頁照樣回 200，那一步只留文字，紀錄寫 HELP missing；圖片網址回 404。
    static final String[][] HELP_EDGE = {
        {"edge-1.png", "下載完成後，下載面板顯示「Trunifact-….exe 不常下載。開啟前，請確定您信任…」。面板關掉了的話，按工具列的下載圖示打開它。"},
        {"edge-2.png", "把滑鼠移到這個檔案上，按「…」（其他動作），再按「保留」。"},
        {"edge-3.png", "出現「開啟之前，請確定您信任 Trunifact-….exe」的對話框，發行者寫「不明」。不要按「刪除」，按它旁邊的箭頭。"},
        {"edge-4.png", "按「仍要保留」。"},
        {"edge-5.png", "檔案保留下來了。按檔名執行安裝檔。"}};
    static final String[][] HELP_CHROME = {
        {"chrome-1.png", "下載完成後，Chrome 不會自己跳出提示。按工具列的下載圖示，會看到「已封鎖可疑的下載作業」。按這個檔案。"},
        {"chrome-2.png", "按「下載可疑的檔案」。"},
        {"chrome-3.png", "顯示「完成」。按檔名執行安裝檔。"}};
    // 英文說明頁（subscription-english 行為 7、D4）：截圖是 assets/ 的 en-*.png，Windows 11 上用 --lang=en-US 開的 Edge 和 Chrome。
    // Edge 1–5 的文字照 2026-12-15 實拍的英文畫面（Edge 159）。Chrome 1–3 的文字照 en-chrome-1…3.png
    // （和 Edge 的截圖同一個提交 552c3ef 加的，SE5 2026-12-15 驗收）；2026-12-21 逐張對照截圖：「Suspicious download blocked」「Download suspicious file」「Done」相符。
    static final String[][] HELP_EDGE_EN = {
        {"en-edge-1.png", "After the download finishes, the Downloads panel shows \"Trunifact-….exe isn't commonly downloaded. Make sure you trust … before you open it.\" If the panel is closed, select the Downloads icon on the toolbar to open it."},
        {"en-edge-2.png", "Move the pointer over the file, select \"…\" (More actions), then select \"Keep\"."},
        {"en-edge-3.png", "A dialog \"Make sure you trust Trunifact-….exe before you open it\" opens. It shows \"Publisher: Unknown\". Do not select \"Delete\". Select the arrow next to it."},
        {"en-edge-4.png", "Select \"Keep anyway\"."},
        {"en-edge-5.png", "The file is kept. Select \"Open file\" under the file name to run the installer."}};
    static final String[][] HELP_CHROME_EN = {
        {"en-chrome-1.png", "After the download finishes, Chrome does not show a prompt. Select the Downloads icon on the toolbar. It shows \"Suspicious download blocked\". Select the file."},
        {"en-chrome-2.png", "Select \"Download suspicious file\"."},
        {"en-chrome-3.png", "The download history shows \"Done\". Select the file name to run the installer."}};
    static final Pattern HELP_IMG = Pattern.compile("(en-)?(edge-[1-5]|chrome-[1-3])\\.png");
    static String pageHelp() {
        List<String> missing = new ArrayList<>();
        StringBuilder b = new StringBuilder(t("<h1>下載安裝檔時，瀏覽器的警告怎麼處理</h1>"
            + "<p>Trunifact 的安裝檔還沒有數位簽章。剛下載完，Edge 和 Chrome 會先把檔案擋下來，顯示「不常下載」或「可疑」的警告。"
            + "這是預期的。照下面的步驟保留檔案，再執行安裝檔。</p>",
            "<h1>Browser warnings when you download the installer</h1>"
            + "<p>The Trunifact installer does not have a digital signature yet. Right after the download, Edge and Chrome block the file and warn that it is \"not commonly downloaded\" or \"suspicious\". "
            + "This is expected. Follow the steps below to keep the file, and then run the installer.</p>")
            + "<p><a class=btn id=download href='" + esc(publicUrl) + "/download'>" + t("下載 Trunifact 安裝檔", "Download the Trunifact installer") + "</a></p>");
        for (Object[] sec : new Object[][]{{"edge", "Microsoft Edge", en() ? HELP_EDGE_EN : HELP_EDGE}, {"chrome", "Google Chrome", en() ? HELP_CHROME_EN : HELP_CHROME}}) {
            b.append("<h2 id=").append(sec[0]).append(">").append(sec[1]).append("</h2><ol>");
            for (String[] st : (String[][]) sec[2]) {
                b.append("<li>").append(esc(st[1]));
                if (Files.isRegularFile(assets.resolve(st[0]))) b.append("<br><img src='/download/help/").append(st[0]).append("' alt='").append(esc(st[1])).append("' style='max-width:100%;border:1px solid #ccc;border-radius:6px;margin-top:6px'>");
                else missing.add(st[0]);
                b.append("</li>");
            }
            b.append("</ol>");
        }
        b.append(t("<h2 id=run>執行安裝檔</h2><p>如果 Windows 顯示「Windows 已保護您的電腦」，按「其他資訊」，再按「仍要執行」。</p>"
            + "<p>安裝完成後打開 Trunifact，貼上授權碼就能啟用。</p>"
            + "<p class=meta>截圖是 Windows 11 繁體中文版的 Edge 和 Chrome。瀏覽器的版本不同時，文字和位置可能稍有不同。</p>",
            "<h2 id=run>Run the installer</h2><p>If Windows shows \"Windows protected your PC\", select \"More info\", then select \"Run anyway\".</p>"
            + "<p>When the installation is complete, open Trunifact and paste your license code to activate it.</p>"
            + "<p class=meta>The screenshots show Edge and Chrome in English on Windows 11. In other browser versions, the text and positions can be slightly different.</p>"));
        if (!missing.isEmpty()) log("HELP missing " + String.join(",", missing) + " in " + assets);
        return shell(t("下載安裝檔的說明", "Help with the installer download"), b.toString());
    }
    /** 說明區塊的首頁截圖（subscribe-page-demo 行為 6、F6）：assets/home-zh.jpg、home-en.jpg；其他名稱 404。 */
    static final Pattern ABOUT_IMG = Pattern.compile("home-(zh|en)\\.jpg");
    static void aboutImage(HttpExchange ex, String name) throws IOException {
        Path f = ABOUT_IMG.matcher(name).matches() ? assets.resolve(name) : null;
        if (f == null || !Files.isRegularFile(f)) { log("ABOUT missing " + name); html(ex, 404, pageNotFound(true)); return; }
        ex.getResponseHeaders().add("Content-Type", "image/jpeg");
        ex.getResponseHeaders().add("Cache-Control", "public, max-age=86400");
        out(ex, 200, Files.readAllBytes(f));
    }
    static void helpImage(HttpExchange ex, String name) throws IOException {
        Path f = HELP_IMG.matcher(name).matches() ? assets.resolve(name) : null;
        if (f == null || !Files.isRegularFile(f)) { log("HELP missing " + name); html(ex, 404, shell(t("找不到這張圖", "Image not found"), t("<h1 class=bad>找不到這張圖</h1>", "<h1 class=bad>Image not found</h1>")
            + "<p><a href='" + P("/download/help") + "'>" + t("回說明頁", "Back to the help page") + "</a></p>")); return; }
        byte[] img = Files.readAllBytes(f);
        ex.getResponseHeaders().add("Content-Type", "image/png");
        ex.getResponseHeaders().add("Cache-Control", "public, max-age=86400");
        out(ex, 200, img);
    }

    // ---------- 給 app 的三組請求（行為 5–8） ----------
    /** 啟用：把安裝識別碼綁到訂閱，取代舊的安裝（D6），再照訂閱狀態派送金鑰。 */
    static synchronized void activate(HttpExchange ex, Sub s, String install, String how) throws Exception {
        if (!s.status.equals("active")) { issue(ex, s, "activate-" + how + " install=" + install + " (not bound)"); return; } // 先驗訂閱狀態；不是 active 就不綁、不取代
        for (Sub o : subs.values()) if (o != s && install.equals(o.install)) { log("UNBIND install=" + install + " from " + o.id); o.install = null; }
        if (s.install != null && !s.install.equals(install)) { s.replaced.add(s.install); log("REPLACED sub=" + s.id + " old=" + s.install); }
        s.replaced.remove(install);
        s.install = install; s.activatedAt = Instant.now().toString(); s.activatedBy = how;
        save();
        log("ACTIVATE sub=" + s.id + " install=" + install + " by=" + how);
        issue(ex, s, "activate-" + how);
    }

    /** 訂閱是 active 才派送金鑰（D2）；canceled 回 subscription-canceled，其他狀態回 subscription-past_due。 */
    static synchronized void issue(HttpExchange ex, Sub s, String via) throws Exception {
        String res; int code;
        if (!s.status.equals("active")) { code = 403; res = "{\"error\":\"" + errorFor(s.status) + "\"}"; }
        else { code = 200; res = "{\"key\":\"" + signKey(s) + "\"}"; s.keys++; s.lastKeyAt = Instant.now().toString(); save(); }
        keyEntry(via + " install=" + s.install + " -> " + code + (code == 200 ? " sub=" + s.id : " " + res));
        json(ex, code, res);
    }
    /**
     * 對 app 的錯誤代碼只有 subscription-canceled 和 subscription-past_due（paddle-checkout 行為 21）。
     * Paddle 的 paused、trialing 這一輪不用；萬一出現，回 subscription-past_due：它們在 D2 算有效（訂閱頁會擋重新訂閱），
     * 「訂閱已取消」頁叫買家重新訂閱會走不通；「訂閱扣款失敗」頁連到 /billing，買家能在 Paddle 的 portal 看到這份訂閱。
     */
    static String errorFor(String status) { return status.equals("canceled") ? "subscription-canceled" : "subscription-past_due"; }
    static synchronized void keyEntry(String e) {
        String entry = Instant.now() + " " + e;
        keyLog.addLast(entry); while (keyLog.size() > 200) keyLog.removeFirst();
        log("KEY " + entry);
    }

    static void activateCode(HttpExchange ex, String body) throws Exception {
        String code = jstr(body, "code"), install = jstr(body, "install");
        if (code == null || install == null || !INSTALL.matcher(install).matches()) { json(ex, 400, "{\"error\":\"bad-request\"}"); return; }
        Sub s;
        synchronized (LicenseServer.class) { s = subByCode(code.trim().toUpperCase(Locale.ROOT)); }
        if (s == null) { log("ACTIVATE-CODE bad-code"); json(ex, 403, "{\"error\":\"bad-code\"}"); return; }
        activate(ex, s, install, "code");
    }

    static void emailStart(HttpExchange ex, String body) throws Exception {
        String email = jstr(body, "email");
        if (email == null || !emailOk(email)) { json(ex, 400, "{\"error\":\"bad-request\"}"); return; } // S1：不是 email 的字串不記
        Sub s;
        Otp o = null;
        synchronized (LicenseServer.class) {
            // 限速（paddle-live D17）：每個 email 都算（不管是不是客戶，回答一樣）。超過就回 429，不寫信，舊的驗證碼照樣有效
            long now = System.currentTimeMillis();
            s = subByEmail(email.trim());
            Deque<Long> d = otpStartsOf(canon(email), s != null, now);
            long wait = d.isEmpty() ? 0 : d.peekLast() + otpMinGapSeconds * 1000 - now;
            if (d.size() >= otpMaxPerHour) wait = Math.max(wait, d.peekFirst() + otpWindowMs - now);
            if (wait > 0) {
                long sec = (wait + 999) / 1000;
                log("OTP-START throttled retry_after=" + sec);
                ex.getResponseHeaders().add("Retry-After", String.valueOf(sec));
                json(ex, 429, "{\"error\":\"too-many-requests\",\"retry_after\":" + sec + "}");
                return;
            }
            d.addLast(now);
            if (s != null) {
                o = new Otp();
                o.otp = rid(4, CODE) + "-" + rid(4, CODE); // S2：8 個英數字（32^8 種，約 1.1 兆），形如 K7PX-3MQD
                o.exp = Instant.now().getEpochSecond() + otpSeconds;
                otps.put(s.id, o); // 新的驗證碼取代同一份訂閱的舊驗證碼（S2：用訂閱編號，不用 email 的寫法）
            }
        }
        // 驗證碼信一律英文（subscription-english D6）
        if (s != null) writeMail("otp", s.email, "Your Trunifact verification code", "Verification code: " + o.otp + "\n\nThis code is valid for " + (otpSeconds / 60)
            + " minutes and works only once. After " + OTP_TRIES + " incorrect attempts, it stops working and you need to request a new one.");
        else log("OTP-START no subscription");
        json(ex, 200, "{\"ok\":true}"); // 沒有訂閱的 email 也回一樣的答案，不透露誰是客戶
    }
    /** email 格式對、而且最長 EMAIL_MAX 字（S1）。驗證碼請求和 POST /start 都用它。 */
    static boolean emailOk(String email) { String e = email.trim(); return e.length() <= EMAIL_MAX && EMAIL.matcher(e).matches(); }
    /**
     * 這個 email 一小時內被接受的驗證碼請求時間（S1；一小時前的已去掉）。客戶的記在 otpStartsSubs，不設上限。
     * 其他 email 記在 otpStarts，依最後一次請求的先後排；先從最舊的一端丟掉一小時內沒有被接受的請求的 email，
     * 這個 email 是新的、而且已經有 otpStartsMax 個時，再丟掉最舊的一個。丟掉的只是非客戶的限速紀錄：
     * 非客戶本來就收不到信，丟掉不會讓誰多收信，也永遠不會擋到客戶。呼叫的人要握著 LicenseServer.class。
     */
    static Deque<Long> otpStartsOf(String key, boolean customer, long now) {
        long cut = now - otpWindowMs;
        Deque<Long> d;
        if (customer) {
            d = otpStartsSubs.get(key);
            if (d == null) { d = otpStarts.remove(key); if (d == null) d = new ArrayDeque<>(); otpStartsSubs.put(key, d); } // 剛成為客戶：沿用之前的紀錄
        } else {
            dropStaleOtpStarts(now);
            d = otpStarts.remove(key);
            if (d == null) {
                d = new ArrayDeque<>();
                if (otpStarts.size() >= otpStartsMax) { otpStarts.remove(otpStarts.keySet().iterator().next()); log("OTP-START full, dropped the oldest non-customer"); }
            }
            otpStarts.put(key, d); // 移到最新的一端
        }
        while (!d.isEmpty() && d.peekFirst() <= cut) d.removeFirst();
        return d;
    }
    /** 從 otpStarts 最舊的一端丟掉最後一次請求在 otpWindowMs 之前的 email（S1、B4）。客戶的 otpStartsSubs 不動。呼叫的人要握著 LicenseServer.class。 */
    static void dropStaleOtpStarts(long now) {
        long cut = now - otpWindowMs;
        for (Iterator<Deque<Long>> it = otpStarts.values().iterator(); it.hasNext(); ) {
            Deque<Long> x = it.next();
            if (!x.isEmpty() && x.peekLast() > cut) break; // 後面的都比它晚請求過
            it.remove();
        }
    }
    /** B4：每 10 秒清一次沒有訂閱的 email 的限速紀錄，不用等下一個請求進來（main 啟動）。 */
    static final java.util.concurrent.ScheduledExecutorService otpSweeper = Executors.newSingleThreadScheduledExecutor(r -> { Thread t = new Thread(r, "otp-sweep"); t.setDaemon(true); return t; });
    static void sweepOtpStarts() { synchronized (LicenseServer.class) { dropStaleOtpStarts(System.currentTimeMillis()); } }

    /** 比對驗證碼用的寫法（S2）：不分大小寫，忽略空白和連字號。 */
    static String otpNorm(String x) { return x.toUpperCase(Locale.ROOT).replaceAll("[\\s-]", ""); }
    static void emailFinish(HttpExchange ex, String body) throws Exception {
        String email = jstr(body, "email"), otp = jstr(body, "otp"), install = jstr(body, "install");
        if (email == null || otp == null || install == null || !INSTALL.matcher(install).matches()) { json(ex, 400, "{\"error\":\"bad-request\"}"); return; }
        Sub s;
        synchronized (LicenseServer.class) {
            s = subByEmail(email.trim());
            Otp o = s == null ? null : otps.get(s.id);
            long now = Instant.now().getEpochSecond();
            boolean bad = s == null || o == null || o.used || now >= o.exp || o.tries >= OTP_TRIES;
            if (!bad && !MessageDigest.isEqual(otpNorm(o.otp).getBytes(StandardCharsets.US_ASCII), otpNorm(otp).getBytes(StandardCharsets.US_ASCII))) { o.tries++; bad = true; }
            if (bad) { log("OTP-FINISH bad-otp" + (o == null ? "" : " tries=" + o.tries)); json(ex, 403, "{\"error\":\"bad-otp\"}"); return; }
            o.used = true;
        }
        activate(ex, s, install, "email");
    }

    static synchronized void apiKey(HttpExchange ex, String body) throws Exception {
        String install = jstr(body, "install");
        if (install == null || !INSTALL.matcher(install).matches()) { json(ex, 400, "{\"error\":\"bad-request\"}"); return; }
        Sub s = subByInstall(install);
        if (s == null) {
            String res = subReplacing(install) != null ? "{\"error\":\"install-replaced\"}" : "{\"error\":\"not-activated\"}";
            keyEntry("key install=" + install + " -> 403 " + res);
            json(ex, 403, res);
            return;
        }
        issue(ex, s, "key");
    }

    // ---------- 管理請求（只在管理埠；給自測用，但正式環境也能呼叫） ----------
    // adminTtl、adminStatus 不分模式：在正式環境呼叫也會改正式的狀態（ttl 改到重啟為止；status 寫進 subscriptions.tsv，
    // Paddle 模式下次通知或對帳時會蓋回 Paddle 的值）。正式環境要不要關掉是待決事項（boundary-cleanup F9），這裡沒有改行為。
    static synchronized void adminTtl(HttpExchange ex, String seconds) throws IOException {
        long v;
        try { v = Long.parseLong(seconds); } catch (RuntimeException e) { json(ex, 400, "{\"error\":\"bad-request\"}"); return; }
        if (v < 1) { json(ex, 400, "{\"error\":\"bad-request\"}"); return; }
        ttlSeconds = v;
        log("ADMIN ttl=" + ttlSeconds);
        json(ex, 200, "{\"ttl_seconds\":" + ttlSeconds + "}");
    }

    static synchronized void adminStatus(HttpExchange ex, String sub, String status) throws IOException {
        Sub s = sub == null ? null : subs.get(sub);
        if (s == null || status == null || !status.matches("active|canceled|past_due")) { json(ex, 400, "{\"error\":\"bad-request\"}"); return; }
        log("ADMIN status sub=" + sub + " " + s.status + " -> " + status);
        s.status = status; save();
        json(ex, 200, "{\"sub\":\"" + sub + "\",\"status\":\"" + status + "\"}");
    }

    static void outboxLatest(HttpExchange ex, String kind) throws IOException {
        if (kind == null || !kind.matches("code|otp|already")) { json(ex, 400, "{\"error\":\"bad-request\"}"); return; }
        Optional<Path> f;
        try (var st = Files.list(outbox)) {
            f = st.filter(p -> p.getFileName().toString().endsWith("-" + kind + ".txt")).max(Comparator.comparing(p -> p.getFileName().toString()));
        }
        if (f.isEmpty()) { json(ex, 404, "{\"error\":\"not-found\"}"); return; }
        text(ex, 200, Files.readString(f.get(), StandardCharsets.UTF_8));
    }

    static synchronized String state() {
        StringBuilder b = new StringBuilder("{\"ttl_seconds\":" + ttlSeconds + ",\"otp_seconds\":" + otpSeconds
            + ",\"server_public_key\":" + q(keysDir.resolve("server-public.b64").toString()) + ",\"installer\":" + q(installerName())
            + ",\"mode\":" + q(paddleMode ? "paddle" : "fake") + (paddleMode ? Paddle.stateJson() : "") + ",\"subscriptions\":[");
        boolean first = true;
        for (Sub s : subs.values()) {
            if (!first) b.append(','); first = false;
            b.append("{\"id\":").append(q(s.id)).append(",\"email\":").append(q(s.email)).append(",\"code\":").append(q(s.code)).append(",\"status\":").append(q(s.status))
             .append(",\"created\":").append(q(s.created)).append(",\"install\":").append(q(s.install)).append(",\"activated_at\":").append(q(s.activatedAt))
             .append(",\"activated_by\":").append(q(s.activatedBy)).append(",\"replaced_installs\":[");
            for (int i = 0; i < s.replaced.size(); i++) { if (i > 0) b.append(','); b.append(q(s.replaced.get(i))); }
            b.append("],\"keys_issued\":").append(s.keys).append(",\"last_key_at\":").append(q(s.lastKeyAt));
            if (paddleMode) b.append(",\"paddle_subscription\":").append(q(s.paddle)).append(",\"paddle_updated_at\":").append(q(s.version)).append(",\"scheduled_change\":").append(q(s.scheduled));
            b.append('}');
        }
        b.append("],\"recent_key_requests\":[");
        boolean f2 = true;
        for (String e : keyLog) { if (!f2) b.append(','); f2 = false; b.append(q(e)); }
        return b.append("]}").toString();
    }
    static String q(String s) { return s == null ? "null" : "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\""; }

    // ---------- 頁面 ----------
    static final String CSS = "<style>body{font-family:'Noto Sans TC','Microsoft JhengHei',sans-serif;background:#f4f1ea;color:#222;margin:0;padding:32px 16px}"
        + ".card{max-width:560px;margin:0 auto;background:#fff;border-radius:12px;padding:28px 32px;box-shadow:0 2px 10px #0002}"
        + "h1{font-size:24px;margin:0 0 12px}.ok{color:#17804a}.bad{color:#b3261e}.meta{color:#777;font-size:13px;word-break:break-all}"
        + ".note{background:#fff7d6;border-left:4px solid #e0b400;padding:10px 14px;font-size:14px;line-height:1.6}"
        + ".btn{display:inline-block;background:#1f4e8c;color:#fff;padding:10px 20px;border-radius:8px;text-decoration:none;border:0;font-size:16px;cursor:pointer;margin:6px 0}"
        + ".tag{display:inline-block;background:#fde68a;padding:2px 8px;border-radius:6px;font-size:12px}"
        + ".code{font-family:Consolas,monospace;font-size:26px;letter-spacing:2px;background:#eef3fb;border:1px dashed #1f4e8c;border-radius:8px;padding:10px 14px;display:inline-block;user-select:all}"
        + "input[type=email]{font-size:16px;padding:8px 10px;width:100%;box-sizing:border-box;border:1px solid #bbb;border-radius:6px}"
        + "ol li{margin:10px 0}.top{max-width:624px;margin:0 auto 16px;color:#555;font-size:13px}"
        + ".foot{max-width:624px;margin:16px auto 0;color:#666;font-size:13px;text-align:center}.foot a{color:#555;margin:0 8px}</style>";
    /** 選方案那一頁說明區塊的樣式（subscribe-page-description F5；第四版加上示範框）。只有那一頁輸出，其他頁的 HTML 不變。 */
    static final String ABOUT_CSS = "<style>#about{font-size:14px;line-height:1.6;margin:0 0 20px}#about p{margin:0 0 14px}#about .what{font-size:16px}#about dl{display:grid;grid-template-columns:84px 1fr;gap:6px 12px;margin:0 0 14px}#about dt{color:#777}#about dd{margin:0}#about h2{font-size:16px;margin:0 0 6px}#about ol{margin:0 0 14px;padding-left:22px}#about ol li{margin:4px 0}#about a{color:#1f4e8c}#about h2{font-size:17px;margin:22px 0 8px;padding-top:14px;border-top:1px solid #ddd}#about h3{font-size:15px;margin:16px 0 6px}#about ul{margin:0 0 12px;padding-left:20px}#about ul li{margin:4px 0}#about figure{margin:0 0 14px}#about figure img{max-width:100%;border:1px solid #ccc;border-radius:6px;display:block}#about figcaption{color:#777;font-size:13px;margin-top:4px}#about .ex{background:#eef3fb;border-radius:8px;padding:10px 14px;margin:0 0 14px}#about .ex p{margin:0 0 6px}#about .ex p:last-child{margin:0}#about .ex b{color:#1f4e8c}#about q{font-style:italic}#about .src{color:#777;font-size:13px}.td{margin:0 0 18px;border:1px solid #ddd;border-radius:10px;padding:12px;background:#fafafa}.td-head{display:flex;flex-wrap:wrap;align-items:baseline;gap:4px 10px;margin:0 0 8px}.td-head b{font-size:15px}.td-fake{color:#777;font-size:12px}#about .td-steps{list-style:none;margin:0;padding:0}#about .td-steps>li{margin:0 0 14px}.td-step{margin:0 0 14px}.td-step:last-child{margin:0}.td-cap{margin:0 0 6px;font-size:14px}.td-n{display:inline-block;min-width:20px;height:20px;line-height:20px;text-align:center;border-radius:10px;background:#1f4e8c;color:#fff;font-size:12px;margin-right:6px}.td-ctl{display:none}.td.is-live .td-ctl{display:flex;align-items:center;gap:6px;flex-wrap:wrap;margin:8px 0 0}.td.is-live .td-step{display:none;margin:0}.td.is-live .td-step.is-on{display:block}.td-ctl button{font:inherit;font-size:13px;border:1px solid #bbb;background:#fff;border-radius:6px;padding:4px 10px;cursor:pointer;color:#222}.td-ctl button:disabled{opacity:.45;cursor:default}.td-dots{display:flex;gap:4px;margin-left:auto}.td-dots button{width:22px;height:22px;padding:0;border-radius:11px;font-size:11px}.td-dots button[aria-current=step]{background:#1f4e8c;border-color:#1f4e8c;color:#fff}.ta{--bg:#f4f6f7;--line:#d6dce0;--line-strong:#7f8a93;--fg:#151d24;--muted:#4f5b65;--accent:#0b6b6b;--accent-soft:#e2f1f0;--ok:#1c7144;--warn:#8a5300;--fail:#b42318;--run:#1f5aa6;background:var(--bg);color:var(--fg);border:1px solid var(--line-strong);border-radius:6px;overflow:hidden;font-size:12.5px;line-height:1.5;font-family:'Noto Sans TC','Microsoft JhengHei',system-ui,sans-serif}.ta-top{display:flex;align-items:center;gap:2px;background:#fff;border-bottom:1px solid var(--line);padding:0 8px;min-height:32px;overflow:hidden;white-space:nowrap}.ta-top span{padding:3px 7px;border-radius:4px;font-weight:600;font-size:12px}.ta-top .b{font-weight:700;font-size:13px;padding-left:0}.ta-top .on{background:var(--accent-soft);color:var(--accent)}.ta-top .set{margin-left:auto;font-weight:400;color:var(--muted)}.ta-body{padding:8px 10px 10px}.ta h4{font-size:14px;margin:0 0 4px}.ta h5{font-size:12.5px;margin:8px 0 4px}.ta p{margin:0 0 6px}.ta .mu{color:var(--muted)}.ta-tree{display:flex;flex-wrap:wrap;gap:4px;margin:0 0 6px}.ta-tree span{background:#fff;border:1px solid var(--line);border-radius:4px;padding:1px 6px;font-size:11.5px}.ta-tree span.cur{border-color:var(--accent);background:var(--accent-soft);color:var(--accent);font-weight:600}.tg{display:inline-block;padding:0 6px;border-radius:999px;font-size:10.5px;font-weight:600;background:#eceff1;color:var(--muted);margin-left:4px;white-space:nowrap}.tg.turn{background:#fbf0dc;color:var(--warn)}.tg.run{background:#e3ecf8;color:var(--run)}.tg.done{background:#e3f1e8;color:var(--ok)}.tg.fail{background:#fbe6e4;color:var(--fail)}.ta-bar{background:#fff;border:1px solid var(--line);border-left:4px solid var(--line-strong);border-radius:4px;padding:5px 8px;margin:0 0 6px}.ta-bar.turn{border-left-color:var(--warn)}.ta-bar.run{border-left-color:var(--run)}.ta-bar.done{border-left-color:var(--ok)}.ta-card{background:#fff;border:1px solid var(--line);border-radius:4px;padding:7px 9px}.ta-in{display:block;border:1px solid var(--line-strong);border-radius:4px;background:#fff;padding:4px 6px;margin:2px 0 6px;min-height:22px}.ta-btn{display:inline-block;background:var(--accent);color:#fff;border-radius:4px;padding:3px 10px;font-weight:600;font-size:12px}.ta-btn.sec{background:#fff;color:var(--fg);border:1px solid var(--line-strong)}.ta-btn.hi{box-shadow:0 0 0 3px #f5c542}.ta ul{margin:0 0 6px;padding-left:16px}.ta li{margin:2px 0}.ta-chk{list-style:none;padding-left:0}.ta-chk li::before{content:'\\2611  ';color:var(--accent)}.ev{display:inline-block;border:1px solid var(--accent);color:var(--accent);border-radius:3px;font-size:10.5px;font-weight:600;padding:0 4px;margin:0 2px;line-height:1.4}.ev.hi{background:var(--accent);color:#fff}.ta-q{border-left:3px solid var(--line-strong);padding:2px 8px;margin:4px 0;background:#fff}.ta-tbl{width:100%;border-collapse:collapse;font-size:11.5px;background:#fff}.ta-tbl th,.ta-tbl td{border-bottom:1px solid var(--line);padding:3px 4px;text-align:left;vertical-align:top}@media(max-width:480px){.ta-top .set{display:none}.ta-top span{padding:3px 4px}.td{padding:10px 8px}}.ta-url{color:var(--accent);text-decoration:underline;word-break:break-all}</style>";
    /** 說明區塊的示範：自動播放、上一步／下一步、步驟點；關掉 JS 或 prefers-reduced-motion 時每一步都攤開。 */
    static final String ABOUT_JS = "<script>(function(){if(!window.matchMedia||matchMedia('(prefers-reduced-motion: reduce)').matches)return;document.querySelectorAll('.td').forEach(function(box){ var steps=[].slice.call(box.querySelectorAll('.td-step'));if(steps.length<2)return; var g=function(k){return box.getAttribute('data-'+k)},L={p:g('prev'),n:g('next'),s:g('pause'),r:g('play'),st:g('step')}; var i=0,timer=null,playing=true,ctl=document.createElement('div');ctl.className='td-ctl'; function b(t,f){var x=document.createElement('button');x.type='button';x.textContent=t;x.addEventListener('click',f);ctl.appendChild(x);return x} var prev=b(L.p,function(){stop();go(i-1)}),next=b(L.n,function(){stop();go(i+1)}),pp=b(L.s,function(){playing?stop():play()}); var dots=document.createElement('div');dots.className='td-dots';ctl.appendChild(dots); var db=steps.map(function(s,k){var x=document.createElement('button');x.type='button';x.textContent=k+1;x.setAttribute('aria-label',L.st.replace('{n}',k+1));x.addEventListener('click',function(){stop();go(k)});dots.appendChild(x);return x}); box.appendChild(ctl);box.classList.add('is-live'); var list=box.querySelector('.td-steps');list.setAttribute('aria-live','polite'); function go(k){i=(k+steps.length)%steps.length;steps.forEach(function(s,j){s.classList.toggle('is-on',j===i)});db.forEach(function(x,j){if(j===i)x.setAttribute('aria-current','step');else x.removeAttribute('aria-current')});} function stop(){playing=false;clearInterval(timer);pp.textContent=L.r} function play(){playing=true;pp.textContent=L.s;clearInterval(timer);timer=setInterval(function(){go(i+1)},4500)} function fix(){var h=0;steps.forEach(function(s){s.classList.add('is-on');h=Math.max(h,s.offsetHeight);s.classList.remove('is-on')});list.style.minHeight=h+'px';go(i)} fix();window.addEventListener('resize',fix); box.addEventListener('mouseenter',function(){if(playing)clearInterval(timer)});box.addEventListener('mouseleave',function(){if(playing)play()}); box.addEventListener('focusin',function(){if(playing)clearInterval(timer)}); play();});})();</script>";
    /** 選方案那一頁的產品說明（第四版）。{SITE} 換成 --site-url，{IMG} 換成首頁截圖的路徑。 */
    static final String ABOUT_ZH = "<div id=about><p class=what id=about-software>Trunifact 是 Windows 的桌面軟體，下載後安裝在你自己的電腦上執行。</p><p class=what>寫下你想弄懂的事。Trunifact 為你網羅、整理資料，附上原文；想法由你自己寫。</p><p id=about-delivery>訂閱費用只是 Trunifact 這個軟體的費用。付款後你拿到授權碼和安裝檔的下載連結；下面每一項功能都由程式在你的電腦上執行。沒有實體商品要寄送。</p><figure><img src='{IMG}' alt='Trunifact 的首頁：學習區、腦力激盪區、資料區三張卡片'><figcaption>Trunifact 的首頁（程式畫面）。開啟後先選區塊：學習區、腦力激盪區或資料區。</figcaption></figure><h2 id=about-functions>程式做什麼：操作示範</h2><p>下面三段示範用虛構的資料，照 Trunifact 的畫面和步驟一步一步演。每一段後面是這個區塊的功能說明。</p><h3>學習區：弄懂一件事</h3><div class=td id=td-learn data-l=zh data-prev=上一步 data-next=下一步 data-pause=暫停 data-play=播放 data-step='第 {n} 步'><p class=td-head><b>學習區：上網研究</b><span class=td-fake>示範資料，內容是虛構的</span></p><ol class=td-steps><li class=td-step id=td-learn-1><p class=td-cap><span class=td-n>1</span>寫下你想弄懂的事，選依據的來源，按「建立學習紀錄」。</p><div class=ta aria-hidden=false><div class=ta-top><span class=b>Trunifact</span><span class=on>學習區</span><span>腦力激盪區</span><span>資料區</span><span class=set>設定</span></div><div class=ta-body><h4>寫一段想法</h4><p>你的想法<span class=ta-in>我想知道霧谷銀芽茶是什麼</span></p><p>依據的來源（建立後不能換）<br>◉ <b>上網研究</b>　○ 資料區</p><span class='ta-btn hi'>建立學習紀錄</span></div></div></li><li class=td-step id=td-learn-2><p class=td-cap><span class=td-n>2</span>程式依你的想法起草結構。</p><div class=ta aria-hidden=false><div class=ta-top><span class=b>Trunifact</span><span class=on>學習區</span><span>腦力激盪區</span><span>資料區</span><span class=set>設定</span></div><div class=ta-body><h4>我想知道霧谷銀芽茶是什麼</h4><p class=mu>來源：上網研究</p><div class=ta-tree><span>想法<span class=\"tg done\">已完成</span></span><span class=cur>結構<span class=\"tg run\">執行中</span></span><span>證據</span><span>歸納</span></div><div class='ta-bar run'><span class=\"tg run\">執行中</span> 正在依你的想法起草結構……</div></div></div></li><li class=td-step id=td-learn-3><p class=td-cap><span class=td-n>3</span>結構起草好了。你可以取消、改字或加項目，再按「開始研究」。</p><div class=ta aria-hidden=false><div class=ta-top><span class=b>Trunifact</span><span class=on>學習區</span><span>腦力激盪區</span><span>資料區</span><span class=set>設定</span></div><div class=ta-body><h4>我想知道霧谷銀芽茶是什麼</h4><p class=mu>來源：上網研究</p><div class=ta-tree><span>想法<span class=\"tg done\">已完成</span></span><span class=cur>結構<span class=\"tg turn\">輪到你</span></span><span>證據</span><span>歸納</span></div><div class='ta-bar turn'><span class=\"tg turn\">輪到你</span> 結構起草好了。可以取消、改字或加項目，再按「開始研究」。　<span class='ta-btn hi'>開始研究</span></div><div class=ta-card><p>結構：<b>七格結構</b>　<span class=mu>自由起草</span></p><h5>定義 <span class=mu>· 一句</span></h5><ul class=ta-chk><li>霧谷銀芽茶是什麼？</li></ul><h5>運作流程 <span class=mu>· 步驟圖</span></h5><ul class=ta-chk><li>霧谷銀芽茶從採摘到成茶經過哪幾步？</li></ul><h5>和基準比較 <span class=mu>· 比較表</span></h5><ul class=ta-chk><li>霧谷銀芽茶和一般綠茶差在哪裡？</li></ul><p class=mu>＋ 加一個項目</p></div></div></div></li><li class=td-step id=td-learn-4><p class=td-cap><span class=td-n>4</span>程式上網找資料，再打開每一個原文查核。</p><div class=ta aria-hidden=false><div class=ta-top><span class=b>Trunifact</span><span class=on>學習區</span><span>腦力激盪區</span><span>資料區</span><span class=set>設定</span></div><div class=ta-body><h4>我想知道霧谷銀芽茶是什麼</h4><p class=mu>來源：上網研究</p><div class=ta-tree><span>想法<span class=\"tg done\">已完成</span></span><span>結構<span class=\"tg done\">已完成</span></span><span class=cur>證據<span class=\"tg run\">執行中</span></span><span>歸納</span></div><div class='ta-bar run'><span class=\"tg run\">執行中</span> 正在依你的結構找資料……</div><div class='ta-bar run'><span class=\"tg run\">執行中</span> 資料找到了，正在打開原文查核……</div></div></div></li><li class=td-step id=td-learn-5><p class=td-cap><span class=td-n>5</span>查核完成。程式用證據填好結構，每一句都標證據編號。</p><div class=ta aria-hidden=false><div class=ta-top><span class=b>Trunifact</span><span class=on>學習區</span><span>腦力激盪區</span><span>資料區</span><span class=set>設定</span></div><div class=ta-body><h4>我想知道霧谷銀芽茶是什麼</h4><p class=mu>來源：上網研究</p><div class=ta-tree><span>想法<span class=\"tg done\">已完成</span></span><span>結構<span class=\"tg done\">已完成</span></span><span>證據<span class=\"tg done\">已完成</span></span><span class=cur>歸納<span class=\"tg turn\">輪到你</span></span></div><div class='ta-bar turn'><span class=\"tg turn\">輪到你</span> 查核完成。先讀下面的歸納，點證據編號可以看原文；再用自己的話重寫想法。</div><div class=ta-card><h5>第 1 輪的歸納 · 定義</h5><p>它屬於哪一種東西，來源說法不一：</p><ul><li>霧谷茶農協會稱它是白茶 <span class=ev>E1</span></li><li>北岸茶葉筆記稱它是綠茶 <span class=ev>E2</span></li><li>河灣茶館稱它是調味茶 <span class=ev>E3</span></li></ul></div></div></div></li><li class=td-step id=td-learn-6><p class=td-cap><span class=td-n>6</span>點證據編號，看到程式從原文取下的句子和原始網址。</p><div class=ta aria-hidden=false><div class=ta-top><span class=b>Trunifact</span><span class=on>學習區</span><span>腦力激盪區</span><span>資料區</span><span class=set>設定</span></div><div class=ta-body><h4>我想知道霧谷銀芽茶是什麼</h4><p class=mu>來源：上網研究</p><div class=ta-tree><span>想法<span class=\"tg done\">已完成</span></span><span>結構<span class=\"tg done\">已完成</span></span><span>證據<span class=\"tg done\">已完成</span></span><span class=cur>歸納<span class=\"tg turn\">輪到你</span></span></div><div class=ta-card><p>霧谷茶農協會稱它是白茶 <span class='ev hi'>E1</span></p><p><b>E1</b>　霧谷銀芽茶介紹<br><span class=mu>growers.example.org</span></p><p class=ta-q>霧谷銀芽茶是只採春季第一批芽頭製成的白茶，不揉捻，只經過萎凋和低溫乾燥。</p><p class=ta-url>https://growers.example.org/mistvale-silver-tea</p></div></div></div></li><li class=td-step id=td-learn-7><p class=td-cap><span class=td-n>7</span>你用自己的話改寫想法。存檔會另存成新的一版，舊版都留著。AI 不替你寫。</p><div class=ta aria-hidden=false><div class=ta-top><span class=b>Trunifact</span><span class=on>學習區</span><span>腦力激盪區</span><span>資料區</span><span class=set>設定</span></div><div class=ta-body><h4>我想知道霧谷銀芽茶是什麼</h4><p class=mu>來源：上網研究</p><div class=ta-tree><span class=cur>想法<span class=\"tg turn\">輪到你</span></span><span>結構<span class=\"tg done\">已完成</span></span><span>證據<span class=\"tg done\">已完成</span></span><span>歸納<span class=\"tg done\">已完成</span></span></div><div class=ta-card><h5>整理你的想法</h5><p class=mu>讀完證據後，用自己的話改寫。存檔會另存成新的一版，舊版都留著。</p><span class=ta-in>霧谷銀芽茶多半被當成白茶：只採春季第一批芽頭，不揉捻。也有來源把它歸成綠茶或調味茶。</span><span class='ta-btn hi'>存成新的一版</span>　<span class=mu>第 1 版 → 第 2 版（目前）</span></div></div></div></li></ol></div><p>寫下你想弄懂的事。程式先起草一份結構，列出要回答哪些問題；你改好之後，它去找資料、打開原文查核，再照結構填成歸納。</p><ul><li>結構由幾個格組成，每一格是一種形式：一句、公式、步驟圖、比較表、清單、問答、關係圖、時間軸。預設的七格結構是：定義、公式、運作流程、和基準比較、組成元件、常見應用、澄清誤解。</li><li>每一筆證據都附上程式從原文取下的句子和原始網址，可以自己點開確認。</li><li>讀完證據後，用自己的話改寫想法。存檔會另存成新的一版，舊版都留著。AI 不替你寫。</li><li>依據也可以選「資料區」：只讀你上傳到資料區的檔，不上網。程式從檔裡取下原句，照想法的主題排好。</li></ul><h3>資料區：讀你自己的檔案</h3><div class=td id=td-data data-l=zh data-prev=上一步 data-next=下一步 data-pause=暫停 data-play=播放 data-step='第 {n} 步'><p class=td-head><b>資料區：讀你自己的檔案</b><span class=td-fake>示範資料，內容是虛構的</span></p><ol class=td-steps><li class=td-step id=td-data-1><p class=td-cap><span class=td-n>1</span>在資料區選檔案上傳，可以一次選好幾個。</p><div class=ta aria-hidden=false><div class=ta-top><span class=b>Trunifact</span><span>學習區</span><span>腦力激盪區</span><span class=on>資料區</span><span class=set>設定</span></div><div class=ta-body><h4>資料區</h4><div class=ta-card><h5>上傳檔案</h5><p>選檔案（可以一次選好幾個）<span class=ta-in>2026 報帳須知.pdf、員工手冊.docx</span></p><p class=mu>收文字檔、有文字層的 PDF、Word、Excel、PowerPoint、ODT、EPUB。圖片和掃描型 PDF 這一輪不收。一個檔最多 15 萬字。</p><span class='ta-btn hi'>上傳</span></div></div></div></li><li class=td-step id=td-data-2><p class=td-cap><span class=td-n>2</span>程式一個一個讀出檔裡的文字。</p><div class=ta aria-hidden=false><div class=ta-top><span class=b>Trunifact</span><span>學習區</span><span>腦力激盪區</span><span class=on>資料區</span><span class=set>設定</span></div><div class=ta-body><h4>資料區</h4><div class=ta-card><h5>這次上傳 <span class=mu>正在處理第 1 個，共 2 個</span></h5><p>2026 報帳須知.pdf <span class='tg run'>處理中</span></p><p>員工手冊.docx <span class=tg>等待中</span></p></div></div></div></li><li class=td-step id=td-data-3><p class=td-cap><span class=td-n>3</span>收下的檔列在資料字典：AI 為每個檔寫檔案摘要和主題清單，你可以手改。</p><div class=ta aria-hidden=false><div class=ta-top><span class=b>Trunifact</span><span>學習區</span><span>腦力激盪區</span><span class=on>資料區</span><span class=set>設定</span></div><div class=ta-body><h4>資料區</h4><div class=ta-card><h5>資料字典 <span class=mu>2 個檔案</span></h5><p><b>2026 報帳須知.pdf</b><br><span class=mu>pdf · 2,140 字 · 2026-12-22 10:03 上傳</span></p><p><span class=mu>檔案摘要（AI 寫的）</span> 公司 2026 年起的費用報帳期限和逾期處理。</p><p><span class=mu>主題清單（AI 寫的）</span></p><ul><li>費用報帳期限</li><li>逾期報帳</li></ul><p class=mu>改摘要　重新產生　改主題清單</p></div></div></div></li><li class=td-step id=td-data-4><p class=td-cap><span class=td-n>4</span>在學習區寫想法，依據選「資料區」：只讀你上傳的檔，不上網。</p><div class=ta aria-hidden=false><div class=ta-top><span class=b>Trunifact</span><span class=on>學習區</span><span>腦力激盪區</span><span>資料區</span><span class=set>設定</span></div><div class=ta-body><h4>寫一段想法</h4><p>你的想法<span class=ta-in>我想弄懂公司的報帳規定</span></p><p>依據的來源（建立後不能換）<br>○ 上網研究　◉ <b>資料區</b></p><span class='ta-btn hi'>建立學習紀錄</span></div></div></li><li class=td-step id=td-data-5><p class=td-cap><span class=td-n>5</span>程式從檔裡取下原句，照想法的主題排好。上面沒有 AI 寫的句子。</p><div class=ta aria-hidden=false><div class=ta-top><span class=b>Trunifact</span><span class=on>學習區</span><span>腦力激盪區</span><span>資料區</span><span class=set>設定</span></div><div class=ta-body><h4>我想弄懂公司的報帳規定</h4><p class=mu>來源：資料區（只讀你上傳的檔，不上網）</p><div class='ta-bar turn'><span class=\"tg turn\">輪到你</span> 讀完了。先讀下面的原句彙整，再用自己的話重寫想法。</div><div class=ta-card><p class=mu>主題是 AI 從想法拆出來的；下面的句子是程式從檔案取下的原句，不是 AI 寫的。</p><h5>1　公司的費用報帳規定</h5><p><b>兩個以上的檔都寫到，請對照</b></p><p><b>2026 報帳須知.pdf</b></p><p class=ta-q>自 2026 年 1 月 1 日起，費用報帳應於費用發生後 14 日內提出，逾期財務部不予受理。</p><p><b>員工手冊.docx</b></p><p class=ta-q>費用報帳應於費用發生後 30 日內提出申請，逾期由部門主管核定是否受理。</p></div></div></div></li></ol></div><p>上傳你自己的檔案。程式讀出檔裡的文字，AI 為每個檔寫一段檔案摘要和一份主題清單。讀不到的檔不收，會寫明原因。檔案摘要和主題清單可以手改，也可以叫 AI 重新產生。</p><p>收文字檔、有文字層的 PDF、Word、Excel、PowerPoint、ODT、EPUB。圖片和掃描型 PDF 這一輪不收。一個檔最多 15 萬字。</p><h3>腦力激盪區：把一個主題，逐筆驗證</h3><div class=td id=td-brain data-l=zh data-prev=上一步 data-next=下一步 data-pause=暫停 data-play=播放 data-step='第 {n} 步'><p class=td-head><b>腦力激盪區：把一個主題逐筆驗證</b><span class=td-fake>示範資料，內容是虛構的</span></p><ol class=td-steps><li class=td-step id=td-brain-1><p class=td-cap><span class=td-n>1</span>新建主題：寫主題和讀者，選語言。</p><div class=ta aria-hidden=false><div class=ta-top><span class=b>Trunifact</span><span>學習區</span><span class=on>腦力激盪區</span><span>資料區</span><span class=set>設定</span></div><div class=ta-body><h4>新建主題</h4><p>主題<span class=ta-in>拉克福市公共自行車計畫：誰在騎、經費從哪裡來、站點怎麼設</span></p><p>讀者<span class=ta-in>想弄懂一個城市公共自行車計畫的人</span></p><p>語言　◉ 中文　○ 英文</p><span class='ta-btn hi'>建立</span></div></div></li><li class=td-step id=td-brain-2><p class=td-cap><span class=td-n>2</span>研究：AI 把主題拆成子題，同時研究 3 個。</p><div class=ta aria-hidden=false><div class=ta-top><span class=b>Trunifact</span><span>學習區</span><span class=on>腦力激盪區</span><span>資料區</span><span class=set>設定</span></div><div class=ta-body><h4>拉克福市公共自行車計畫：誰在騎、經費從哪裡來、站點怎麼設</h4><p class=mu>語言：中文　☑ 自動接續</p><div class=ta-tree><span class=cur>研究<span class=\"tg run\">執行中</span></span><span>查核</span><span>大綱</span><span>製作</span><span>驗收</span></div><div class='ta-bar run'><span class=\"tg run\">執行中</span> 研究中：2/3 完成（同時 3 個）</div><div class=ta-card><h5>子題</h5><ul><li>01　誰在騎 <span class='tg done'>已完成</span></li><li>02　經費從哪裡來 <span class='tg done'>已完成</span></li><li>03　站點怎麼設 <span class='tg run'>執行中</span></li></ul></div></div></div></li><li class=td-step id=td-brain-3><p class=td-cap><span class=td-n>3</span>查核：程式打開每個網址並切句，AI 只回句子編號。</p><div class=ta aria-hidden=false><div class=ta-top><span class=b>Trunifact</span><span>學習區</span><span class=on>腦力激盪區</span><span>資料區</span><span class=set>設定</span></div><div class=ta-body><h4>拉克福市公共自行車計畫：誰在騎、經費從哪裡來、站點怎麼設</h4><p class=mu>語言：中文　☑ 自動接續</p><div class=ta-tree><span>研究<span class=\"tg done\">已完成</span></span><span class=cur>查核<span class=\"tg run\">執行中</span></span><span>大綱</span><span>製作</span><span>驗收</span></div><div class='ta-bar run'><span class=\"tg run\">執行中</span> 查核：抓取來源 18/39</div><p class=mu>程式打開每個網址並切句，AI 只回句子編號，程式組出 evidence.md 和 not-evidence.md。</p></div></div></li><li class=td-step id=td-brain-4><p class=td-cap><span class=td-n>4</span>證據清單：每一筆的引句和標題，都是程式從來源原文取下的。</p><div class=ta aria-hidden=false><div class=ta-top><span class=b>Trunifact</span><span>學習區</span><span class=on>腦力激盪區</span><span>資料區</span><span class=set>設定</span></div><div class=ta-body><h4>拉克福市公共自行車計畫：誰在騎、經費從哪裡來、站點怎麼設</h4><p class=mu>語言：中文　☑ 自動接續</p><div class=ta-tree><span>研究<span class=\"tg done\">已完成</span></span><span class=cur>查核<span class=\"tg done\">已完成</span></span><span>大綱</span><span>製作</span><span>驗收</span></div><div class=ta-card><h5>查核 › 證據</h5><p class=mu>方法：程式打開每個網址，把頁面文字切成句子並編號；AI 只回句子編號；引句、標題、日期句都是程式從來源原文取下的。<br>共 27 筆證據；不是證據 1 筆，見 `verified/not-evidence.md`。</p><table class=ta-tbl><tr><th>編號</th><th>來源</th><th>引句</th></tr><tr><td>E1<br><span class=mu>01 R-1</span></td><td><b>拉克福公共自行車 2025 年度報告</b><br>網站：larkford.example.org</td><td><span class=mu>〔S1〕</span>2025 年，拉克福公共自行車在 38 個站點共有 41.2 萬次租借，其中六成在平日早上 7 點到 9 點。</td></tr></table></div></div></div></li><li class=td-step id=td-brain-5><p class=td-cap><span class=td-n>5</span>找不到原文的說法不算證據，另外列出原因。</p><div class=ta aria-hidden=false><div class=ta-top><span class=b>Trunifact</span><span>學習區</span><span class=on>腦力激盪區</span><span>資料區</span><span class=set>設定</span></div><div class=ta-body><h4>拉克福市公共自行車計畫：誰在騎、經費從哪裡來、站點怎麼設</h4><p class=mu>語言：中文　☑ 自動接續</p><div class=ta-tree><span>研究<span class=\"tg done\">已完成</span></span><span class=cur>查核<span class=\"tg done\">已完成</span></span><span>大綱</span><span>製作</span><span>驗收</span></div><div class=ta-card><h5>不是證據（1 筆）</h5><table class=ta-tbl><tr><th>研究項目</th><th>網址</th><th>原因</th></tr><tr><td>03 R-2</td><td class=ta-url>https://example.net/larkford-news</td><td>頁面沒有句子寫這件事（共 84 句）</td></tr></table></div></div></div></li><li class=td-step id=td-brain-6><p class=td-cap><span class=td-n>6</span>大綱：你讀過後按「核准大綱」，才進入製作。</p><div class=ta aria-hidden=false><div class=ta-top><span class=b>Trunifact</span><span>學習區</span><span class=on>腦力激盪區</span><span>資料區</span><span class=set>設定</span></div><div class=ta-body><h4>拉克福市公共自行車計畫：誰在騎、經費從哪裡來、站點怎麼設</h4><p class=mu>語言：中文　☑ 自動接續</p><div class=ta-tree><span>研究<span class=\"tg done\">已完成</span></span><span>查核<span class=\"tg done\">已完成</span></span><span class=cur>大綱<span class=\"tg turn\">輪到你</span></span><span>製作</span><span>驗收</span></div><div class='ta-bar turn'><span class=\"tg turn\">輪到你</span> 看完後按上方的「核准大綱」。核准後才能進入製作。　<span class='ta-btn hi'>核准大綱</span></div><div class=ta-card><h5>大綱</h5><ol><li>誰在騎</li><li>平日早上的通勤租借</li><li>經費從哪裡來</li></ol></div></div></div></li><li class=td-step id=td-brain-7><p class=td-cap><span class=td-n>7</span>驗收：彙整資訊裡的事實說法都標證據，點一下看原文引句。你看過後按「驗收通過」，只有你能驗收。</p><div class=ta aria-hidden=false><div class=ta-top><span class=b>Trunifact</span><span>學習區</span><span class=on>腦力激盪區</span><span>資料區</span><span class=set>設定</span></div><div class=ta-body><h4>拉克福市公共自行車計畫：誰在騎、經費從哪裡來、站點怎麼設</h4><p class=mu>語言：中文　☑ 自動接續</p><div class=ta-tree><span>研究<span class=\"tg done\">已完成</span></span><span>查核<span class=\"tg done\">已完成</span></span><span>大綱<span class=\"tg done\">已完成</span></span><span>製作<span class=\"tg done\">已完成</span></span><span class=cur>驗收<span class=\"tg turn\">輪到你</span></span></div><div class='ta-bar turn'><span class=\"tg turn\">輪到你</span> 先打開彙整資訊看過，再按上方的「驗收通過」。只有你能驗收。　<span class='ta-btn hi'>驗收通過</span></div><div class=ta-card><p>2025 年拉克福公共自行車在 38 個站點共有 41.2 萬次租借，六成在平日早上的通勤時段。<span class='ev hi'>E1</span></p><p class=ta-q>2025 年，拉克福公共自行車在 38 個站點共有 41.2 萬次租借，其中六成在平日早上 7 點到 9 點。<br><span class=mu>larkford.example.org</span></p></div></div></div></li><li class=td-step id=td-brain-8><p class=td-cap><span class=td-n>8</span>匯出：已驗收的彙整資訊可以下載成四種格式。</p><div class=ta aria-hidden=false><div class=ta-top><span class=b>Trunifact</span><span>學習區</span><span class=on>腦力激盪區</span><span>資料區</span><span class=set>設定</span></div><div class=ta-body><h4>拉克福市公共自行車計畫：誰在騎、經費從哪裡來、站點怎麼設</h4><p class=mu>語言：中文　☑ 自動接續</p><div class=ta-tree><span>研究<span class=\"tg done\">已完成</span></span><span>查核<span class=\"tg done\">已完成</span></span><span>大綱<span class=\"tg done\">已完成</span></span><span>製作<span class=\"tg done\">已完成</span></span><span class=cur>驗收<span class=\"tg done\">已完成</span></span></div><div class=ta-card><h5>匯出</h5><p><span class='ta-btn sec'>下載 .md</span> 彙整資訊的文字（Markdown）。</p><p><span class='ta-btn sec'>下載 .html</span> 一個檔案，離線也能打開；CSS、JS、圖片、影片都在檔案裡。</p><p><span class='ta-btn sec'>下載 .docx</span> 可編輯的 Word 文件。</p><p><span class='ta-btn sec'>下載 .pptx</span> 可編輯的投影片，16:9。</p><p class=mu>只有已驗收的彙整資訊可以匯出。</p></div></div></div></li></ol></div><p>腦力激盪區把主題拆成問題，找出各方說法，再一筆一筆回到原始頁面核對。找不到原文的說法，不算證據。</p><ul><li>照研究、查核、大綱、製作、驗收五個階段進行。彙整資訊裡每個事實說法都標證據，連回原文。</li><li>每一筆證據有原始網址、網站、日期和程式取下的原文引句。</li><li>已驗收的彙整資訊可以匯出：Markdown（.md）、HTML（一個檔案，離線也能打開）、Word（.docx）、PowerPoint（.pptx，16:9）。</li></ul><h3>原文由程式取下，不是 AI 寫的</h3><ol><li><b>找</b>：AI 找出哪一句和你的問題有關。</li><li><b>取</b>：程式從來源取下那一句，不是 AI 重打的字。</li><li><b>對</b>：原文就在旁邊，由你對照、判斷。</li></ol><h2 id=about-included>包含什麼、不包含什麼</h2><dl><dt>平台</dt><dd>Windows 電腦上的桌面程式</dd><dt>電腦台數</dt><dd>1 台；在新的電腦啟用後，舊的那台停止使用</dd><dt>用途</dt><dd>學習區、腦力激盪區、資料區</dd><dt>AI</dt><dd>不包含。用你自己的 API key 或本機模型；AI 的費用直接付給 AI 服務</dd><dt>AI 連線</dt><dd>支援 OpenAI、Claude 的 API key，和 OpenAI 相容接口。用 OpenAI 相容接口或本機模型上網研究時，另外需要 Parallel 的 key。</dd><dt>你的資料</dt><dd>你的彙整資訊、brief、提示、上傳的檔案、研究和查核的紀錄，都存在你的電腦上，不會送給我們。你的 AI 服務 API key 存在你的電腦上，只送給對應的 AI 服務。</dd><dt>介面語言</dt><dd>繁體中文、English，在設定頁選，可以隨時改</dd><dt>彙整資訊語言</dt><dd>中文或英文，建立主題時選定</dd><dt>匯出</dt><dd>Markdown、HTML、Word、PowerPoint；只有已驗收的彙整資訊可以匯出</dd></dl><h2 id=about-requirements>系統需求</h2><dl><dt>作業系統</dt><dd>Windows；安裝版在 Windows 11 上驗收過</dd><dt>瀏覽器</dt><dd>Microsoft Edge 或 Google Chrome。Trunifact 啟動後在你的瀏覽器打開，網址是你自己的電腦（127.0.0.1）</dd><dt>網路</dt><dd>Trunifact 大約每天會連到我們的訂閱伺服器一次，確認訂閱還有效，所以你的電腦需要能連上網路</dd><dt>安裝檔</dt><dd>Trunifact-0.0.1.exe，約 95 MB。裝在你自己的 Windows 帳號下，有開始功能表和桌面捷徑，可以從「應用程式」解除安裝</dd><dt>安裝時</dt><dd>安裝檔還沒有數位簽章，所以 Edge 和 Chrome 會顯示「不常下載」或「可疑」的警告。這是預期的，照步驟保留檔案就能安裝：<a href='/download/help'>看有截圖的步驟</a></dd></dl><h2>付款之後</h2><ol><li>授權碼會寄到你付款時填的 email。</li><li>用信裡的連結下載 Trunifact 安裝檔。</li><li>執行安裝檔。打開 Trunifact，貼上授權碼啟用。</li></ol><dl><dt>價格</dt><dd>每月 US$5；含稅的實際金額以 Paddle 結帳畫面為準</dd><dt>取消</dt><dd>你可以隨時取消：到 Paddle 的客戶頁面取消。取消後不會再扣款，你可以用到這一期結束。</dd><dt>退款</dt><dd>每一次扣款後的 14 天內，你都可以申請退回那一次的全部金額，不需要說明原因。</dd></dl><p><a id=about-product href='{SITE}/products/content'>看 Trunifact 做什麼 →</a></p></div>";
    static final String ABOUT_EN = "<div id=about><p class=what id=about-software>Trunifact is desktop software for Windows. You download it and run it on your own computer.</p><p class=what>Write down what you want to understand. Trunifact gathers and organizes the material for you, with the source text attached; you write your own ideas.</p><p id=about-delivery>The subscription fee pays for the Trunifact software only. After you pay, you get a license code and a link to download the installer. Every function below is carried out by the program on your computer. Nothing physical is shipped.</p><figure><img src='{IMG}' alt='The Trunifact start screen with three cards: Learning, Brainstorm and Data'><figcaption>The Trunifact start screen (program screenshot). When you open it, you first pick a zone: the Learning zone, the Brainstorming zone or the Data zone.</figcaption></figure><h2 id=about-functions>What the program does: walkthroughs</h2><p>The three walkthroughs below use made-up data and follow Trunifact's screens and steps one by one. Each one is followed by a description of that zone's functions.</p><h3>Learning zone: understand one thing</h3><div class=td id=td-learn data-l=en data-prev=Previous data-next=Next data-pause=Pause data-play=Play data-step='Step {n}'><p class=td-head><b>Learning zone: web research</b><span class=td-fake>Sample data. The content is made up.</span></p><ol class=td-steps><li class=td-step id=td-learn-1><p class=td-cap><span class=td-n>1</span>Write down what you want to understand, pick the source, and press \"Create learning record\".</p><div class=ta aria-hidden=false><div class=ta-top><span class=b>Trunifact</span><span class=on>Learning</span><span>Brainstorm</span><span>Data</span><span class=set>Settings</span></div><div class=ta-body><h4>Write an idea</h4><p>Your idea<span class=ta-in>What is Mistvale silver tea?</span></p><p>Source (cannot be changed after creation)<br>◉ <b>Web research</b>&nbsp;&nbsp;○ Data</p><span class='ta-btn hi'>Create learning record</span></div></div></li><li class=td-step id=td-learn-2><p class=td-cap><span class=td-n>2</span>The program drafts a structure from your idea.</p><div class=ta aria-hidden=false><div class=ta-top><span class=b>Trunifact</span><span class=on>Learning</span><span>Brainstorm</span><span>Data</span><span class=set>Settings</span></div><div class=ta-body><h4>What is Mistvale silver tea?</h4><p class=mu>Source: web research</p><div class=ta-tree><span>Idea<span class=\"tg done\">Done</span></span><span class=cur>Structure<span class=\"tg run\">Running</span></span><span>Evidence</span><span>Overview</span></div><div class='ta-bar run'><span class=\"tg run\">Running</span> Drafting a structure from your idea…</div></div></div></li><li class=td-step id=td-learn-3><p class=td-cap><span class=td-n>3</span>The structure is drafted. You can uncheck, reword or add items, then press \"Start research\".</p><div class=ta aria-hidden=false><div class=ta-top><span class=b>Trunifact</span><span class=on>Learning</span><span>Brainstorm</span><span>Data</span><span class=set>Settings</span></div><div class=ta-body><h4>What is Mistvale silver tea?</h4><p class=mu>Source: web research</p><div class=ta-tree><span>Idea<span class=\"tg done\">Done</span></span><span class=cur>Structure<span class=\"tg turn\">Your turn</span></span><span>Evidence</span><span>Overview</span></div><div class='ta-bar turn'><span class=\"tg turn\">Your turn</span> The structure is drafted. You can uncheck, reword or add items, then press \"Start research\".&nbsp;&nbsp;<span class='ta-btn hi'>Start research</span></div><div class=ta-card><p>Structure: <b>Seven-slot structure</b>&nbsp;&nbsp;<span class=mu>Free draft</span></p><h5>Definition <span class=mu>· Sentence</span></h5><ul class=ta-chk><li>What is Mistvale silver tea?</li></ul><h5>How it works <span class=mu>· Steps</span></h5><ul class=ta-chk><li>What steps does Mistvale silver tea go through from picking to finished tea?</li></ul><h5>Compared with the baseline <span class=mu>· Comparison table</span></h5><ul class=ta-chk><li>How is Mistvale silver tea different from ordinary green tea?</li></ul><p class=mu>+ Add an item</p></div></div></div></li><li class=td-step id=td-learn-4><p class=td-cap><span class=td-n>4</span>The program finds sources on the web, then opens each original to fact-check it.</p><div class=ta aria-hidden=false><div class=ta-top><span class=b>Trunifact</span><span class=on>Learning</span><span>Brainstorm</span><span>Data</span><span class=set>Settings</span></div><div class=ta-body><h4>What is Mistvale silver tea?</h4><p class=mu>Source: web research</p><div class=ta-tree><span>Idea<span class=\"tg done\">Done</span></span><span>Structure<span class=\"tg done\">Done</span></span><span class=cur>Evidence<span class=\"tg run\">Running</span></span><span>Overview</span></div><div class='ta-bar run'><span class=\"tg run\">Running</span> Finding sources for your structure…</div><div class='ta-bar run'><span class=\"tg run\">Running</span> Sources found. Opening the originals to fact-check…</div></div></div></li><li class=td-step id=td-learn-5><p class=td-cap><span class=td-n>5</span>Fact-check done. The program fills the structure with evidence, and every sentence carries an evidence number.</p><div class=ta aria-hidden=false><div class=ta-top><span class=b>Trunifact</span><span class=on>Learning</span><span>Brainstorm</span><span>Data</span><span class=set>Settings</span></div><div class=ta-body><h4>What is Mistvale silver tea?</h4><p class=mu>Source: web research</p><div class=ta-tree><span>Idea<span class=\"tg done\">Done</span></span><span>Structure<span class=\"tg done\">Done</span></span><span>Evidence<span class=\"tg done\">Done</span></span><span class=cur>Overview<span class=\"tg turn\">Your turn</span></span></div><div class='ta-bar turn'><span class=\"tg turn\">Your turn</span> Fact-check done. Read the overview below first; click an evidence number to see the original. Then rewrite your idea in your own words.</div><div class=ta-card><h5>Round 1 overview · Definition</h5><p>Sources describe what kind of thing it is differently:</p><ul><li>The Mistvale Growers' Association calls it a white tea. <span class=ev>E1</span></li><li>North Shore Tea Notes calls it a green tea. <span class=ev>E2</span></li><li>Riverbend Teahouse calls it a scented tea. <span class=ev>E3</span></li></ul></div></div></div></li><li class=td-step id=td-learn-6><p class=td-cap><span class=td-n>6</span>Select an evidence number to see the sentence the program took from the original, and the original URL.</p><div class=ta aria-hidden=false><div class=ta-top><span class=b>Trunifact</span><span class=on>Learning</span><span>Brainstorm</span><span>Data</span><span class=set>Settings</span></div><div class=ta-body><h4>What is Mistvale silver tea?</h4><p class=mu>Source: web research</p><div class=ta-tree><span>Idea<span class=\"tg done\">Done</span></span><span>Structure<span class=\"tg done\">Done</span></span><span>Evidence<span class=\"tg done\">Done</span></span><span class=cur>Overview<span class=\"tg turn\">Your turn</span></span></div><div class=ta-card><p>The Mistvale Growers' Association calls it a white tea. <span class='ev hi'>E1</span></p><p><b>E1</b>&nbsp;&nbsp;About Mistvale silver tea<br><span class=mu>growers.example.org</span></p><p class=ta-q>Mistvale silver tea is a white tea made only from the first spring buds. It is not rolled; it is only withered and dried at a low temperature.</p><p class=ta-url>https://growers.example.org/mistvale-silver-tea</p></div></div></div></li><li class=td-step id=td-learn-7><p class=td-cap><span class=td-n>7</span>You rewrite your idea in your own words. Saving creates a new version; older versions are kept. The AI does not write it for you.</p><div class=ta aria-hidden=false><div class=ta-top><span class=b>Trunifact</span><span class=on>Learning</span><span>Brainstorm</span><span>Data</span><span class=set>Settings</span></div><div class=ta-body><h4>What is Mistvale silver tea?</h4><p class=mu>Source: web research</p><div class=ta-tree><span class=cur>Idea<span class=\"tg turn\">Your turn</span></span><span>Structure<span class=\"tg done\">Done</span></span><span>Evidence<span class=\"tg done\">Done</span></span><span>Overview<span class=\"tg done\">Done</span></span></div><div class=ta-card><h5>Work on your idea</h5><p class=mu>After reading the evidence, rewrite your idea in your own words. Saving creates a new version; older versions are kept.</p><span class=ta-in>Mistvale silver tea is mostly described as a white tea: only the first spring buds, not rolled. Some sources call it a green tea or a scented tea.</span><span class='ta-btn hi'>Save as a new version</span>&nbsp;&nbsp;<span class=mu>Version 1 → Version 2 (current)</span></div></div></div></li></ol></div><p>Write down what you want to understand. The program first drafts a structure that lists the questions to answer; after you edit it, it finds sources, opens the originals to fact-check them, and fills the structure in as an overview.</p><ul><li>A structure is made of slots, and each slot has one form: sentence, formula, steps, comparison table, list, Q&amp;A, relationship map or timeline. The default seven-slot structure is: Definition, Formula, How it works, Compared with the baseline, Components, Common uses, Clearing up a misconception.</li><li>Each evidence item comes with the sentences the program took from the original and the original URL, so you can open it and check.</li><li>After reading the evidence, rewrite your idea in your own words. Saving creates a new version; older versions are kept. The AI does not write it for you.</li><li>You can also choose the Data zone as the source: the program reads only the files you uploaded, not the web, takes excerpts from the files and arranges them by the topics of your idea.</li></ul><h3>Data zone: read your own files</h3><div class=td id=td-data data-l=en data-prev=Previous data-next=Next data-pause=Pause data-play=Play data-step='Step {n}'><p class=td-head><b>Data zone: read your own files</b><span class=td-fake>Sample data. The content is made up.</span></p><ol class=td-steps><li class=td-step id=td-data-1><p class=td-cap><span class=td-n>1</span>In the Data zone, choose files to upload. You can choose several at once.</p><div class=ta aria-hidden=false><div class=ta-top><span class=b>Trunifact</span><span>Learning</span><span>Brainstorm</span><span class=on>Data</span><span class=set>Settings</span></div><div class=ta-body><h4>Data</h4><div class=ta-card><h5>Upload files</h5><p>Choose files (you can choose several at once)<span class=ta-in>2026 Expense Claim Guide.pdf, Employee Handbook.docx</span></p><p class=mu>Accepts text files, PDFs with a text layer, Word, Excel, PowerPoint, ODT and EPUB. Images and scanned PDFs are not accepted for now. Up to 150,000 characters per file.</p><span class='ta-btn hi'>Upload</span></div></div></div></li><li class=td-step id=td-data-2><p class=td-cap><span class=td-n>2</span>The program reads the text in each file, one at a time.</p><div class=ta aria-hidden=false><div class=ta-top><span class=b>Trunifact</span><span>Learning</span><span>Brainstorm</span><span class=on>Data</span><span class=set>Settings</span></div><div class=ta-body><h4>Data</h4><div class=ta-card><h5>This upload <span class=mu>Processing 1 of 2</span></h5><p>2026 Expense Claim Guide.pdf <span class='tg run'>Processing</span></p><p>Employee Handbook.docx <span class=tg>Waiting</span></p></div></div></div></li><li class=td-step id=td-data-3><p class=td-cap><span class=td-n>3</span>Received files are listed in the data dictionary. The AI writes a file summary and a topic list for each file; you can edit them.</p><div class=ta aria-hidden=false><div class=ta-top><span class=b>Trunifact</span><span>Learning</span><span>Brainstorm</span><span class=on>Data</span><span class=set>Settings</span></div><div class=ta-body><h4>Data</h4><div class=ta-card><h5>Data dictionary <span class=mu>2 files</span></h5><p><b>2026 Expense Claim Guide.pdf</b><br><span class=mu>pdf · 2,140 characters · Uploaded 2026-12-22 10:03</span></p><p><span class=mu>File summary (written by the AI)</span> The company's deadline for expense claims from 2026, and what happens to late claims.</p><p><span class=mu>Topic list (written by the AI)</span></p><ul><li>Expense claim deadline</li><li>Late claims</li></ul><p class=mu>Edit summary&nbsp;&nbsp;Regenerate&nbsp;&nbsp;Edit topic list</p></div></div></div></li><li class=td-step id=td-data-4><p class=td-cap><span class=td-n>4</span>In the Learning zone, write an idea and choose Data as the source: the program reads only the files you uploaded, not the web.</p><div class=ta aria-hidden=false><div class=ta-top><span class=b>Trunifact</span><span class=on>Learning</span><span>Brainstorm</span><span>Data</span><span class=set>Settings</span></div><div class=ta-body><h4>Write an idea</h4><p>Your idea<span class=ta-in>I want to understand how expense claims work at our company</span></p><p>Source (cannot be changed after creation)<br>○ Web research&nbsp;&nbsp;◉ <b>Data</b></p><span class='ta-btn hi'>Create learning record</span></div></div></li><li class=td-step id=td-data-5><p class=td-cap><span class=td-n>5</span>The program takes excerpts from the files and arranges them by the topics of your idea. No sentence here is written by the AI.</p><div class=ta aria-hidden=false><div class=ta-top><span class=b>Trunifact</span><span class=on>Learning</span><span>Brainstorm</span><span>Data</span><span class=set>Settings</span></div><div class=ta-body><h4>I want to understand how expense claims work at our company</h4><p class=mu>Source: Data (reads only your uploaded files, not the web)</p><div class='ta-bar turn'><span class=\"tg turn\">Your turn</span> Done reading. Read the excerpt digest below first, then rewrite your idea in your own words.</div><div class=ta-card><p class=mu>The topics were split from your idea by the AI; the sentences below are excerpts the program took from the files, not written by the AI.</p><h5>1&nbsp;&nbsp;expense claims</h5><p><b>Two or more files cover this; compare them</b></p><p><b>2026 Expense Claim Guide.pdf</b></p><p class=ta-q>From 1 January 2026, expense claims must be submitted within 14 days of the date the expense was incurred, and the Finance Department will reject late claims.</p><p><b>Employee Handbook.docx</b></p><p class=ta-q>Expense claims must be submitted within 30 days of the date the expense was incurred; late claims are accepted only at the department manager's discretion.</p></div></div></div></li></ol></div><p>Upload your own files. The program reads the text in each file, and the AI writes a file summary and a topic list for it. Files that cannot be read are not received, and the reason is shown. You can edit file summaries and topic lists yourself, or have the AI regenerate them.</p><p>Accepts text files, PDFs with a text layer, Word, Excel, PowerPoint, ODT and EPUB. Images and scanned PDFs are not accepted for now. Up to 150,000 characters per file.</p><h3>Brainstorming zone: verify a topic, claim by claim</h3><div class=td id=td-brain data-l=en data-prev=Previous data-next=Next data-pause=Pause data-play=Play data-step='Step {n}'><p class=td-head><b>Brainstorming zone: verify a topic, claim by claim</b><span class=td-fake>Sample data. The content is made up.</span></p><ol class=td-steps><li class=td-step id=td-brain-1><p class=td-cap><span class=td-n>1</span>New topic: write the topic and the readers, and pick the language.</p><div class=ta aria-hidden=false><div class=ta-top><span class=b>Trunifact</span><span>Learning</span><span class=on>Brainstorm</span><span>Data</span><span class=set>Settings</span></div><div class=ta-body><h4>New topic</h4><p>Topic<span class=ta-in>The Larkford city bike program: who rides, how it is funded, how stations are placed</span></p><p>Readers<span class=ta-in>People who want to understand a city bike program</span></p><p>Language&nbsp;&nbsp;○ Chinese&nbsp;&nbsp;◉ English</p><span class='ta-btn hi'>Create</span></div></div></li><li class=td-step id=td-brain-2><p class=td-cap><span class=td-n>2</span>Research: the AI splits the topic into subtopics and researches 3 at a time.</p><div class=ta aria-hidden=false><div class=ta-top><span class=b>Trunifact</span><span>Learning</span><span class=on>Brainstorm</span><span>Data</span><span class=set>Settings</span></div><div class=ta-body><h4>The Larkford city bike program: who rides, how it is funded, how stations are placed</h4><p class=mu>Language: English&nbsp;&nbsp;☑ Auto-continue</p><div class=ta-tree><span class=cur>Research<span class=\"tg run\">Running</span></span><span>Fact-check</span><span>Outline</span><span>Production</span><span>Review</span></div><div class='ta-bar run'><span class=\"tg run\">Running</span> Researching: 2/3 done (3 at a time)</div><div class=ta-card><h5>Subtopics</h5><ul><li>01&nbsp;&nbsp;Who rides <span class='tg done'>Done</span></li><li>02&nbsp;&nbsp;Where the money comes from <span class='tg done'>Done</span></li><li>03&nbsp;&nbsp;How stations are placed <span class='tg run'>Running</span></li></ul></div></div></div></li><li class=td-step id=td-brain-3><p class=td-cap><span class=td-n>3</span>Fact-check: the program opens each URL and splits it into sentences. The AI only returns sentence numbers.</p><div class=ta aria-hidden=false><div class=ta-top><span class=b>Trunifact</span><span>Learning</span><span class=on>Brainstorm</span><span>Data</span><span class=set>Settings</span></div><div class=ta-body><h4>The Larkford city bike program: who rides, how it is funded, how stations are placed</h4><p class=mu>Language: English&nbsp;&nbsp;☑ Auto-continue</p><div class=ta-tree><span>Research<span class=\"tg done\">Done</span></span><span class=cur>Fact-check<span class=\"tg run\">Running</span></span><span>Outline</span><span>Production</span><span>Review</span></div><div class='ta-bar run'><span class=\"tg run\">Running</span> Fact-check: fetching sources 18/39</div><p class=mu>The program opens each URL and splits it into sentences. The AI only returns sentence numbers. The program builds evidence.md and not-evidence.md.</p></div></div></li><li class=td-step id=td-brain-4><p class=td-cap><span class=td-n>4</span>Evidence list: the quotes and titles of every item are taken by the program from the source text.</p><div class=ta aria-hidden=false><div class=ta-top><span class=b>Trunifact</span><span>Learning</span><span class=on>Brainstorm</span><span>Data</span><span class=set>Settings</span></div><div class=ta-body><h4>The Larkford city bike program: who rides, how it is funded, how stations are placed</h4><p class=mu>Language: English&nbsp;&nbsp;☑ Auto-continue</p><div class=ta-tree><span>Research<span class=\"tg done\">Done</span></span><span class=cur>Fact-check<span class=\"tg done\">Done</span></span><span>Outline</span><span>Production</span><span>Review</span></div><div class=ta-card><h5>Fact-check › Evidence</h5><p class=mu>Method: the program opens each URL, splits the page text into numbered sentences, and the AI returns only sentence numbers. Quotes, titles and date sentences are all taken by the program from the source text.<br>27 evidence items; 1 not evidence, see `verified/not-evidence.md`.</p><table class=ta-tbl><tr><th>No.</th><th>Source</th><th>Quotes</th></tr><tr><td>E1<br><span class=mu>01 R-1</span></td><td><b>Larkford Bike Share annual report 2025</b><br>Site: larkford.example.org</td><td><span class=mu>[S1]</span>In 2025, Larkford Bike Share recorded 412,000 rides across 38 stations; six in ten took place on weekday mornings between 7 and 9 a.m.</td></tr></table></div></div></div></li><li class=td-step id=td-brain-5><p class=td-cap><span class=td-n>5</span>A claim without source text does not count as evidence; it is listed separately with the reason.</p><div class=ta aria-hidden=false><div class=ta-top><span class=b>Trunifact</span><span>Learning</span><span class=on>Brainstorm</span><span>Data</span><span class=set>Settings</span></div><div class=ta-body><h4>The Larkford city bike program: who rides, how it is funded, how stations are placed</h4><p class=mu>Language: English&nbsp;&nbsp;☑ Auto-continue</p><div class=ta-tree><span>Research<span class=\"tg done\">Done</span></span><span class=cur>Fact-check<span class=\"tg done\">Done</span></span><span>Outline</span><span>Production</span><span>Review</span></div><div class=ta-card><h5>Not evidence (1 item)</h5><table class=ta-tbl><tr><th>Research item</th><th>URL</th><th>Reason</th></tr><tr><td>03 R-2</td><td class=ta-url>https://example.net/larkford-news</td><td>No sentence on the page says this (84 sentences)</td></tr></table></div></div></div></li><li class=td-step id=td-brain-6><p class=td-cap><span class=td-n>6</span>Outline: you read it and press \"Approve outline\". Production starts only after approval.</p><div class=ta aria-hidden=false><div class=ta-top><span class=b>Trunifact</span><span>Learning</span><span class=on>Brainstorm</span><span>Data</span><span class=set>Settings</span></div><div class=ta-body><h4>The Larkford city bike program: who rides, how it is funded, how stations are placed</h4><p class=mu>Language: English&nbsp;&nbsp;☑ Auto-continue</p><div class=ta-tree><span>Research<span class=\"tg done\">Done</span></span><span>Fact-check<span class=\"tg done\">Done</span></span><span class=cur>Outline<span class=\"tg turn\">Your turn</span></span><span>Production</span><span>Review</span></div><div class='ta-bar turn'><span class=\"tg turn\">Your turn</span> When you have read it, press \"Approve outline\" above. Production starts only after approval.&nbsp;&nbsp;<span class='ta-btn hi'>Approve outline</span></div><div class=ta-card><h5>Outline</h5><ol><li>Who rides</li><li>Weekday morning commuter rides</li><li>Where the money comes from</li></ol></div></div></div></li><li class=td-step id=td-brain-7><p class=td-cap><span class=td-n>7</span>Review: every factual claim in the compiled information is marked with its evidence; select it to see the quote. You read it and press \"Accept\"; only you can accept it.</p><div class=ta aria-hidden=false><div class=ta-top><span class=b>Trunifact</span><span>Learning</span><span class=on>Brainstorm</span><span>Data</span><span class=set>Settings</span></div><div class=ta-body><h4>The Larkford city bike program: who rides, how it is funded, how stations are placed</h4><p class=mu>Language: English&nbsp;&nbsp;☑ Auto-continue</p><div class=ta-tree><span>Research<span class=\"tg done\">Done</span></span><span>Fact-check<span class=\"tg done\">Done</span></span><span>Outline<span class=\"tg done\">Done</span></span><span>Production<span class=\"tg done\">Done</span></span><span class=cur>Review<span class=\"tg turn\">Your turn</span></span></div><div class='ta-bar turn'><span class=\"tg turn\">Your turn</span> Open the compiled information and read it first, then press \"Accept\" above. Only you can accept it.&nbsp;&nbsp;<span class='ta-btn hi'>Accept</span></div><div class=ta-card><p>In 2025, Larkford Bike Share had 412,000 rides at 38 stations, six in ten of them in the weekday morning commute. <span class='ev hi'>E1</span></p><p class=ta-q>In 2025, Larkford Bike Share recorded 412,000 rides across 38 stations; six in ten took place on weekday mornings between 7 and 9 a.m.<br><span class=mu>larkford.example.org</span></p></div></div></div></li><li class=td-step id=td-brain-8><p class=td-cap><span class=td-n>8</span>Export: accepted compiled information can be downloaded in four formats.</p><div class=ta aria-hidden=false><div class=ta-top><span class=b>Trunifact</span><span>Learning</span><span class=on>Brainstorm</span><span>Data</span><span class=set>Settings</span></div><div class=ta-body><h4>The Larkford city bike program: who rides, how it is funded, how stations are placed</h4><p class=mu>Language: English&nbsp;&nbsp;☑ Auto-continue</p><div class=ta-tree><span>Research<span class=\"tg done\">Done</span></span><span>Fact-check<span class=\"tg done\">Done</span></span><span>Outline<span class=\"tg done\">Done</span></span><span>Production<span class=\"tg done\">Done</span></span><span class=cur>Review<span class=\"tg done\">Done</span></span></div><div class=ta-card><h5>Export</h5><p><span class='ta-btn sec'>Download .md</span> The compiled information text (Markdown).</p><p><span class='ta-btn sec'>Download .html</span> One file that opens offline. CSS, JS, images and videos are inside the file.</p><p><span class='ta-btn sec'>Download .docx</span> An editable Word document.</p><p><span class='ta-btn sec'>Download .pptx</span> Editable slides, 16:9.</p><p class=mu>Only accepted compiled information can be exported.</p></div></div></div></li></ol></div><p>The Brainstorming zone breaks a topic into questions, finds what different sources say, and then verifies each claim against the original page, one by one. A claim without source text does not count as evidence.</p><ul><li>It works in five stages: research, fact-check, outline, production, review. Every factual claim in the compiled information is marked with its evidence, which links back to the source text.</li><li>Each evidence item has the original URL, the site, the date and the quotes the program took from the source text.</li><li>Accepted compiled information can be exported as Markdown (.md), HTML (one file that opens offline), Word (.docx) or PowerPoint (.pptx, 16:9).</li></ul><h3>The program takes the source text. The AI does not write it.</h3><ol><li><b>Find</b>: The AI finds which sentence is about your question.</li><li><b>Take</b>: The program takes that sentence from the source. The AI does not retype it.</li><li><b>Check</b>: The source text is right beside it, so you compare and decide.</li></ol><h2 id=about-included>What is included and what is not</h2><dl><dt>Platform</dt><dd>A desktop program for Windows computers</dd><dt>Computers</dt><dd>One computer; activating on a new computer stops the old one</dd><dt>Use</dt><dd>Learning zone, Brainstorming zone, Data zone</dd><dt>AI</dt><dd>Not included. Use your own API key or a local model; you pay the AI service directly</dd><dt>AI connection</dt><dd>Supports OpenAI and Claude API keys, and OpenAI-compatible endpoints. To research online with an OpenAI-compatible endpoint or a local model, you also need a Parallel key.</dd><dt>Your data</dt><dd>Your compiled information, briefs, prompts, uploaded files, research and checking records stay on your computer and are not sent to us. Your AI service API keys are stored on your computer and sent only to the matching AI service.</dd><dt>Interface</dt><dd>English or Traditional Chinese; choose on the Settings page and change it at any time</dd><dt>Compiled information language</dt><dd>Chinese or English, chosen when you create a topic</dd><dt>Export</dt><dd>Markdown, HTML, Word, PowerPoint; only accepted compiled information can be exported</dd></dl><h2 id=about-requirements>System requirements</h2><dl><dt>System</dt><dd>Windows; the installed version was accepted on Windows 11</dd><dt>Browser</dt><dd>Microsoft Edge or Google Chrome. When Trunifact starts, it opens in your browser at an address on your own computer (127.0.0.1)</dd><dt>Internet</dt><dd>About once a day, Trunifact connects to our subscription server to confirm that your subscription is still active, so your computer needs an internet connection</dd><dt>Installer</dt><dd>Trunifact-0.0.1.exe, about 95 MB. It installs under your own Windows account, adds Start menu and desktop shortcuts, and can be uninstalled from Apps</dd><dt>When you install</dt><dd>The installer does not have a digital signature yet, so Edge and Chrome warn that it is \"not commonly downloaded\" or \"suspicious\". This is expected: <a href='/en/download/help'>see the steps with screenshots</a></dd></dl><h2>After you pay</h2><ol><li>We send the license code to the email you used to pay.</li><li>Download the Trunifact installer from the link in the email.</li><li>Run the installer. Open Trunifact and paste your license code to activate it.</li></ol><dl><dt>Price</dt><dd>US$5 per month; the amount you actually pay, including tax, is the amount shown at Paddle's checkout</dd><dt>Cancel</dt><dd>You can cancel at any time on Paddle's customer page. After you cancel there are no more charges, and you can keep using Trunifact until the end of the current billing period.</dd><dt>Refunds</dt><dd>Within 14 days after any charge, you can ask for the full amount of that charge back, without giving a reason.</dd></dl><p><a id=about-product href='{SITE}/en/products/content'>See what Trunifact does →</a></p></div>";
    /** 頁面上方的一行：假付款模式和 sandbox 寫明不會真的收費；正式環境只寫「Trunifact 訂閱」（paddle-live 行為 4）。 */
    static String topLine() {
        if (!paddleMode) return t("Trunifact 訂閱（測試用的本機伺服器，不會真的收費）", "Trunifact subscription (local test server; you are not charged)");
        return Paddle.live ? t("Trunifact 訂閱", "Trunifact subscription") : t("Trunifact 訂閱（Paddle sandbox，測試卡不會真的收費）", "Trunifact subscription (Paddle sandbox; test cards are not charged)");
    }
    /** 每一頁的頁尾：官網的服務條款、隱私權政策、退款政策（paddle-live 行為 2）。英文頁連到官網的 /en/ 版（subscription-english 行為 2）。 */
    static String footer() {
        String site = esc(siteUrl) + (en() ? "/en" : "");
        return "<div class=foot id=legal><a id=terms href='" + site + "/terms'>" + t("服務條款", "Terms of Service") + "</a><a id=privacy href='" + site + "/privacy'>" + t("隱私權政策", "Privacy Policy") + "</a>"
            + "<a id=refund href='" + site + "/refund'>" + t("退款政策", "Refund Policy") + "</a></div>";
    }
    /** 切換語言的連結（subscription-english 行為 4、D5、D9）：放在頁首區塊的外面。中文頁顯示 English，英文頁顯示 中文。 */
    static String langSwitch() {
        // L2：開頭連續的 / 和 \ 收成一個 /，連結只能連到本站（//evil.example、/\evil.example 會被瀏覽器當成別的網站）。
        // 夾在中間的 tab、換行（%09、%0A、%0D）也一起收掉：瀏覽器解析網址時會先刪掉它們，/<tab>/evil.example 就變成 //evil.example。
        String here = HERE.get().replaceFirst("^[/\\\\\\t\\n\\r]+", "/");
        String to = en() ? here : "/en" + here;
        return "<div id=lang style='max-width:624px;margin:0 auto 12px;text-align:right;font-size:13px'><a id=lang-switch href='" + esc(to) + "' "
            + (en() ? "lang=zh-Hant hreflang=zh-Hant>中文" : "lang=en hreflang=en>English") + "</a></div>";
    }
    static String shell(String title, String body) { return shell(title, "", body); }
    /** headExtra：只有這一頁要的樣式，接在共用樣式後面。 */
    static String shell(String title, String headExtra, String body) {
        return "<!doctype html><html lang=" + t("zh-Hant", "en") + "><meta charset=utf-8><meta name=viewport content='width=device-width,initial-scale=1'><title>" + title + "</title>" + CSS
            + (en() ? "<style>.meta{word-break:normal;overflow-wrap:anywhere}</style>" : "")   // 英文頁：.meta 不在單字中間斷行；中文頁不變
            + headExtra + "<body><div class=top id=top>" + topLine() + "</div>" + langSwitch() + "<div class=card>" + body + "</div>" + footer() + "</body></html>";
    }
    /** 選方案那一頁的產品說明（subscribe-page-demo 行為 2、3）：文字逐字照 design/features/subscribe-page-demo/prototype/ 的兩頁；價格、台數或用途改變時，官網產品頁也要改。 */
    static String about() {
        String h = (en() ? ABOUT_EN : ABOUT_ZH).replace("{SITE}", esc(siteUrl)).replace("{IMG}", P("/about/home-" + t("zh", "en") + ".jpg"));
        return h.substring(0, h.length() - "</div>".length()) + ABOUT_JS + "</div>"; // 示範的 JS 放在區塊的最後
    }
    static final String ABOUT_GAP = "<div style='height:20px'></div>";
    /** 選方案那一頁（subscribe-page-demo 行為 1）：標題 → 方案框和按鈕 → 說明區塊。方案框的 HTML 不變。 */
    static String pageSubscribe() {
        if (en()) return shell("Subscribe to Trunifact", ABOUT_CSS, "<h1>Choose a plan</h1>" + "<div style='border:2px solid #1f4e8c;border-radius:10px;padding:16px 20px'>"
            + "<span class=tag>Early Access</span><h2 style='margin:8px 0'>Trunifact Early Access · US$5 per month</h2>"
            + "<p>Monthly subscription. You can use Trunifact while your subscription is active.</p><a class=btn id=plan-early-access href='/en/checkout?plan=early-access'>Choose Early Access</a></div>" + ABOUT_GAP + about());
        return shell("訂閱 Trunifact", ABOUT_CSS, "<h1>選擇方案</h1>" + "<div style='border:2px solid #1f4e8c;border-radius:10px;padding:16px 20px'>"
            + "<span class=tag>Early Access</span><h2 style='margin:8px 0'>Trunifact Early Access　US$5／月</h2>"
            + "<p>每月訂閱。訂閱有效時，Trunifact 才能使用。</p><a class=btn id=plan-early-access href='/checkout?plan=early-access'>選擇 Early Access</a></div>" + ABOUT_GAP + about());
    }
    static String pageCheckout(String err) {
        if (en()) return shell("Payment", "<h1>Payment</h1><p>Plan: Early Access · US$5 per month</p><p>This is a test page with a fake payment. The button creates an active subscription. You are not charged.</p>"
            + (err == null ? "" : "<p class=bad id=error>" + esc(err) + "</p>")
            + "<form method=post action=/en/pay><input type=hidden name=plan value=early-access><p><label>Email (we send your license code here)<br><input type=email name=email id=email required></label></p>"
            + "<button class=btn id=pay>Complete payment (fake)</button></form>");
        return shell("付款", "<h1>付款</h1><p>方案：Early Access　US$5／月</p><p>這一頁是測試用的假付款。按下按鈕就建立一筆有效的訂閱，不會收費。</p>"
            + (err == null ? "" : "<p class=bad id=error>" + esc(err) + "</p>")
            + "<form method=post action=/pay><input type=hidden name=plan value=early-access><p><label>Email（收授權碼）<br><input type=email name=email id=email required></label></p>"
            + "<button class=btn id=pay>付款完成（假）</button></form>");
    }
    /** 有沒有安裝檔可以下載。 */
    static boolean downloadAvailable() { return releaseUrl != null || installerName() != null; }
    static String pageThanks(Sub s) {
        if (en()) {
            String dl = downloadAvailable() ? "<a class=btn id=download href='" + esc(publicUrl) + "/download'>Download the Trunifact installer</a>"
                                            : "<span class=bad id=no-installer>The installer is not available yet. Come back to this page later.</span>";
            return shell("Payment complete", "<h1 class=ok>Payment complete</h1><p>Your Early Access subscription is active. We also sent your license code to " + esc(s.email) + ".</p>"
                + "<p>Your license code:<br><span class=code id=license-code>" + s.code + "</span></p>"
                + "<ol><li>" + dl + "</li>"
                + "<li>Run the installer.</li>"
                + "<li>Open Trunifact and paste your license code to activate it. If you lose the license code, you can also enter this email in Trunifact and activate with the 8-character verification code that we email to you.</li></ol>"
                + "<p class=note id=unsigned-note><b>Your browser blocks the installer at first.</b> The installer does not have a digital signature yet, so Edge and Chrome warn that it is \"not commonly downloaded\" or \"suspicious\". "
                + "This is expected. Follow the steps to keep the file, and then install it: <a id=help href='" + esc(publicUrl) + "/en/download/help'>see the steps with screenshots</a>.</p>"
                + "<p class=meta>One subscription works on one computer. If you activate it on another computer, the first computer stops working with it.<br>Subscription ID " + s.id + "</p>");
        }
        String dl = downloadAvailable() ? "<a class=btn id=download href='" + esc(publicUrl) + "/download'>下載 Trunifact 安裝檔</a>"
                                        : "<span class=bad id=no-installer>安裝檔還沒放上來，請稍後再回到這一頁。</span>";
        return shell("付款完成", "<h1 class=ok>付款完成</h1><p>Early Access 訂閱已生效。授權碼也寄到了 " + esc(s.email) + "。</p>"
            + "<p>你的授權碼：<br><span class=code id=license-code>" + s.code + "</span></p>"
            + "<ol><li>" + dl + "</li>"
            + "<li>執行安裝檔。</li>"
            + "<li>打開 Trunifact，貼上授權碼啟用。忘了授權碼時，也可以在 Trunifact 裡輸入這個 email，用信裡的 8 碼驗證碼啟用。</li></ol>"
            + "<p class=note id=unsigned-note><b>下載時瀏覽器會先擋下安裝檔。</b>安裝檔還沒有數位簽章，所以 Edge 和 Chrome 會顯示「不常下載」或「可疑」的警告。"
            + "這是預期的，照步驟保留檔案就能安裝：<a id=help href='" + esc(publicUrl) + "/download/help'>看有截圖的步驟</a>。</p>"
            + "<p class=meta>一份訂閱只能在一台電腦上啟用。在另一台電腦啟用後，原來的電腦就不能用。<br>訂閱編號 " + s.id + "</p>");
    }

    // ---------- Paddle 模式（規格 paddle-checkout、paddle-live；sandbox 和正式環境都接，由 PADDLE_API_KEY 的開頭決定） ----------
    // 密鑰只從環境變數讀（F3）：PADDLE_API_KEY、PADDLE_CLIENT_TOKEN、PADDLE_WEBHOOK_SECRET。不寫檔、不寫紀錄。
    // 設定檔（不含密鑰）：PRICE_ID、NTFSET_ID、PORTAL_URL。沒給 --paddle-config 時，sandbox 讀這個檔旁邊的 paddle-sandbox.conf，
    // 正式環境讀旁邊的 paddle-live.conf（init()）。NTFSET_ID 伺服器只寫進紀錄和 /admin/state，不用它設定通知目的地
    // （本機 sandbox 由 start-paddle.ps1、stop-paddle.ps1 讀它去改通知目的地）。
    @SuppressWarnings("unchecked")
    static final class Paddle {
        static String BASE;
        static final String VALID_STATUSES = "active,past_due,trialing,paused"; // 「有效」＝不是 canceled（D2）
        static String apiKey, clientToken, priceId, ntfsetId, portalUrl, secret;
        static final java.net.http.HttpClient http = java.net.http.HttpClient.newBuilder().connectTimeout(java.time.Duration.ofSeconds(10)).build();
        static final java.util.concurrent.ExecutorService worker = Executors.newSingleThreadExecutor(); // 事件和對帳依序處理
        static final Set<String> seen = new HashSet<>();
        static Path eventsLog, seenFile, rawDir;
        static final Map<String, Integer> counters = new TreeMap<>();
        static String lastSync = "";
        /** 環境（paddle-live F1）：sandbox 或 live，由 PADDLE_API_KEY 的開頭決定。 */
        static String env = "-";
        static boolean live = false;
        static synchronized void count(String k) { counters.merge(k, 1, Integer::sum); }

        /**
         * Paddle 官方文件（api-reference/about/authentication）：API key 是 pdl_sdbx_apikey_…（sandbox）或 pdl_live_apikey_…（live）；
         * client-side token sandbox 是 test_ 開頭、live 是 live_ 開頭。API 網址 sandbox-api.paddle.com／api.paddle.com。
         * 兩種開頭都不是（例如沒有前綴的舊格式 key）就不啟動：分不出環境。回傳 null 表示可以；否則是錯誤訊息（不含 key）。
         */
        static String detectEnv(String key, String token) {
            if (key.startsWith("pdl_sdbx_")) { env = "sandbox"; live = false; }
            else if (key.startsWith("pdl_live_")) { env = "live"; live = true; }
            else return "PADDLE_API_KEY 的開頭不是 pdl_sdbx_ 也不是 pdl_live_，分不出 sandbox 或正式環境";
            String want = live ? "live_" : "test_";
            if (!token.startsWith(want)) return "PADDLE_CLIENT_TOKEN 和 API key 的環境不一致（" + env + " 的 client token 要是 " + want + " 開頭）";
            return null;
        }

        static void init() throws Exception {
            apiKey = System.getenv("PADDLE_API_KEY"); clientToken = System.getenv("PADDLE_CLIENT_TOKEN"); secret = System.getenv("PADDLE_WEBHOOK_SECRET");
            if (blank(apiKey) || blank(clientToken) || blank(secret)) throw new IllegalStateException("Paddle 模式要有環境變數 PADDLE_API_KEY、PADDLE_CLIENT_TOKEN、PADDLE_WEBHOOK_SECRET");
            String bad = detectEnv(apiKey, clientToken);
            if (bad != null) throw new IllegalStateException(bad);
            BASE = paddleApi != null ? paddleApi : live ? "https://api.paddle.com" : "https://sandbox-api.paddle.com";
            Path f = (idsFile != null ? idsFile : sourceDir().resolve(live ? "paddle-live.conf" : "paddle-sandbox.conf")).toAbsolutePath().normalize();
            Map<String, String> ids = new HashMap<>();
            for (String l : Files.readAllLines(f, StandardCharsets.UTF_8)) { if (l.startsWith("#")) continue; int i = l.indexOf('='); if (i > 0) ids.put(l.substring(0, i).trim(), l.substring(i + 1).trim()); }
            priceId = ids.get("PRICE_ID"); ntfsetId = ids.get("NTFSET_ID"); portalUrl = ids.get("PORTAL_URL");
            if (blank(priceId)) throw new IllegalStateException("設定檔缺 PRICE_ID：" + f);
            eventsLog = data.resolve("events.log"); seenFile = data.resolve("seen-events.txt"); rawDir = data.resolve("events");
            Files.createDirectories(rawDir);
            if (Files.exists(seenFile)) for (String l : Files.readAllLines(seenFile)) if (!l.isBlank()) seen.add(l.trim());
            log("PADDLE env=" + env + " api=" + BASE + " price=" + priceId + " destination=" + ntfsetId + " portal=" + portalUrl + " seen-events=" + seen.size()
                + " start-limit=" + startPerMinute + "pm/" + startPerSource + "ps window=" + startWindowMs / 1000 + "s");
            sweeper.scheduleAtFixedRate(Paddle::sweepStarts, 10, 10, java.util.concurrent.TimeUnit.SECONDS); // S5：每 10 秒清掉一分鐘前的來源 IP
            HttpServer w = HttpServer.create(new InetSocketAddress("127.0.0.1", webhookPort), 50);
            w.setExecutor(Executors.newFixedThreadPool(4));
            w.createContext("/webhooks/paddle", Paddle::webhook);
            w.createContext("/", ex -> { ex.sendResponseHeaders(404, -1); ex.close(); }); // 經 tunnel 只開放 webhook 這一條路徑
            w.start();
            // 啟動時對帳（行為 16）：排在通知前面，等它做完才開訂閱頁和 app 的埠
            worker.submit(() -> reconcile("startup")).get();
        }
        static boolean blank(String s) { return s == null || s.isBlank(); }

        // ----- API -----
        static Map<String, Object> call(String method, String path, String body) throws Exception {
            var b = java.net.http.HttpRequest.newBuilder(java.net.URI.create(BASE + path)).timeout(java.time.Duration.ofSeconds(20))
                .header("Authorization", "Bearer " + apiKey).header("Paddle-Version", "1");
            if (body != null) b.header("Content-Type", "application/json").method(method, java.net.http.HttpRequest.BodyPublishers.ofString(body));
            else b.method(method, java.net.http.HttpRequest.BodyPublishers.noBody());
            long t0 = System.nanoTime();
            var r = http.send(b.build(), java.net.http.HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            long ms = (System.nanoTime() - t0) / 1_000_000;
            String shown = path.replaceAll("email=[^&]*", "email=…"); // S5：紀錄不寫沒付款的人的 email
            log("PADDLE-API " + method + " " + shown + " -> " + r.statusCode() + " " + ms + "ms");
            if (r.statusCode() / 100 != 2) throw new IOException("Paddle API " + method + " " + shown + " -> " + r.statusCode() + " " + r.body().substring(0, Math.min(300, r.body().length())));
            return (Map<String, Object>) Json.parse(r.body());
        }
        static String customerEmail(String ctm) throws Exception { return str(get(call("GET", "/customers/" + ctm, null), "data", "email")); }

        // ----- 對帳：列出 Early Access price 的全部訂閱，補上本機的狀態 -----
        static String reconcile(String why) {
            long t0 = System.nanoTime();
            int listed = 0, created = 0, changed = 0, same = 0, skipped = 0;
            try {
                String next = "/subscriptions?price_id=" + priceId + "&per_page=200";
                while (next != null) {
                    Map<String, Object> r = call("GET", next, null);
                    for (Object o : (List<Object>) r.get("data")) {
                        Map<String, Object> d = (Map<String, Object>) o; listed++;
                        boolean known; synchronized (LicenseServer.class) { known = subByPaddle(str(d.get("id"))) != null; }
                        if (!known && "canceled".equals(d.get("status"))) { skipped++; continue; } // 本機沒有、已取消：不補建
                        String a = upsert(d);
                        if (a.startsWith("created")) created++; else if (a.startsWith("unchanged") || a.startsWith("stale")) same++; else changed++;
                        if (!a.startsWith("unchanged")) log("SYNC " + d.get("id") + " " + a);
                    }
                    Map<String, Object> pg = (Map<String, Object>) get(r, "meta", "pagination");
                    next = pg != null && Boolean.TRUE.equals(pg.get("has_more")) ? str(pg.get("next")).replace(BASE, "") : null;
                }
            } catch (Exception e) { log("SYNC-ERR " + e); lastSync = why + " error " + e.getMessage(); return lastSync; }
            long ms = (System.nanoTime() - t0) / 1_000_000;
            lastSync = Instant.now() + " " + why + " listed=" + listed + " created=" + created + " changed=" + changed + " unchanged=" + same + " skipped-canceled=" + skipped + " ms=" + ms;
            log("SYNC " + lastSync);
            return lastSync;
        }

        /** 套用一份 Paddle 訂閱的狀態。updated_at 比本機記的舊就不套用（亂序的舊事件不能蓋掉新狀態）。 */
        static String upsert(Map<String, Object> d) throws Exception {
            String pid = str(d.get("id")), st = str(d.get("status")), ver = str(d.get("updated_at")), ctm = str(d.get("customer_id"));
            Map<String, Object> sc = (Map<String, Object>) d.get("scheduled_change");
            String sched = sc == null ? null : sc.get("action") + "@" + sc.get("effective_at");
            Sub s; boolean created = false;
            synchronized (LicenseServer.class) { s = subByPaddle(pid); }
            if (s == null) {
                String email = customerEmail(ctm); // 訂閱事件沒有 email，用 customer_id 查
                synchronized (LicenseServer.class) {
                    s = subByPaddle(pid);
                    if (s == null) {
                        s = new Sub(); created = true;
                        do { s.id = "sub_" + rid(10, LOWER); } while (subs.containsKey(s.id));
                        s.paddle = pid; s.email = email; s.status = st; s.created = Instant.now().toString();
                        do { s.code = "TRUN-" + rid(4, CODE) + "-" + rid(4, CODE) + "-" + rid(4, CODE); } while (subByCode(s.code) != null);
                        byte[] t = new byte[24]; rnd.nextBytes(t); s.token = b64u(t);
                        subs.put(s.id, s);
                        // S5：付款了才存結帳。照 custom_data 的 order 建這一筆，完成頁的 token 從結帳編號算得出來；不再用 email 猜是哪一筆
                        Order link = null; String cdo = str(get(d, "custom_data", "order"));
                        if (cdo != null && cdo.matches(ORDER_ID) && !orders.containsKey(cdo)) {
                            link = new Order(); link.id = cdo; link.token = orderToken(cdo); link.email = email; link.created = Instant.now().toString(); link.sub = s.id;
                            orders.put(cdo, link);
                        }
                        int others = 0; for (Sub o : subs.values()) if (o != s && canon(o.email).equals(canon(email)) && !o.status.equals("canceled")) others++;
                        log("PADDLE-SUB created sub=" + s.id + " paddle=" + pid + " email=" + email + " order=" + (link == null ? "-" : link.id));
                        // 已知限度 1：Paddle 不擋第二份訂閱。只寫警告，不改行為。
                        if (others > 0) log("WARNING second-valid-subscription email=" + email + " new=" + s.id + " other-valid=" + others);
                    }
                }
            }
            String old; boolean mail;
            synchronized (LicenseServer.class) {
                if (!created && s.version != null && ver != null && Instant.parse(ver).isBefore(Instant.parse(s.version)))
                    return "stale " + ver + " < " + s.version + " (kept " + s.status + ")";
                old = created ? "new" : s.status;
                boolean unchanged = !created && Objects.equals(s.status, st) && Objects.equals(s.version, ver) && Objects.equals(s.scheduled, sched);
                s.status = st; s.version = ver; s.scheduled = sched;
                mail = st.equals("active") && !s.mailed;
                if (mail) s.mailed = true;
                save();
                if (unchanged && !mail) return "unchanged " + st;
            }
            if (mail) mailCode(s);
            return (created ? "created " : "") + s.id + " " + old + "->" + st + (sched == null ? "" : " scheduled=" + sched);
        }
        static Sub subByPaddle(String pid) { for (Sub s : subs.values()) if (pid != null && pid.equals(s.paddle)) return s; return null; }

        // ----- webhook -----
        static void webhook(HttpExchange ex) throws IOException {
            if (!ex.getRequestMethod().equals("POST")) { ex.sendResponseHeaders(405, -1); ex.close(); return; }
            long recv = System.currentTimeMillis();
            byte[] raw = body(ex, MAX_WEBHOOK_BODY); // S4：通知最多 1 MB
            if (raw == null) { tooLarge(ex); return; }
            String v = verify(raw, ex.getRequestHeaders().getFirst("Paddle-Signature"), Instant.now().getEpochSecond(), 5);
            if (!v.equals("VALID")) { count("signature_failed"); log("WEBHOOK reject " + v + " bytes=" + raw.length); ex.sendResponseHeaders(401, -1); ex.close(); return; }
            count("signature_ok");
            // 依序處理（單一執行緒），處理完才回 200。處理失敗回 500，Paddle 會重送（sandbox 3 次）；漏掉的靠啟動對帳補。
            // Paddle 要 5 秒內回應：4 秒還沒做完就先回 200，讓它繼續做。
            var job = worker.submit(() -> { process(new String(raw, StandardCharsets.UTF_8), recv); return null; });
            int code;
            try { job.get(4, java.util.concurrent.TimeUnit.SECONDS); code = 200; }
            catch (java.util.concurrent.TimeoutException e) { code = 200; log("WEBHOOK slow, answered 200 before processing finished"); }
            catch (Exception e) { code = 500; count("process_error"); log("WEBHOOK-ERR " + e.getCause()); }
            ex.sendResponseHeaders(code, -1); ex.close();
        }

        static void process(String body, long recv) throws Exception {
            Map<String, Object> e = (Map<String, Object>) Json.parse(body);
            String id = str(e.get("event_id")), type = String.valueOf(e.get("event_type")), occ = str(e.get("occurred_at"));
            Map<String, Object> d = e.get("data") instanceof Map<?, ?> m ? (Map<String, Object>) m : null;
            String sid = d == null ? null : type.startsWith("subscription.") ? str(d.get("id")) : str(d.get("subscription_id"));
            String action;
            if (id == null || id.startsWith("ntfsimevt_")) action = "drop-simulation"; // 模擬器的通知不進正式流程（行為 14）
            else if (seen.contains(id)) action = "duplicate";                          // 同一個通知只處理一次（行為 15）
            else {
                List<String> prices = pricesOf(d);
                if (!prices.contains(priceId)) action = "drop-price " + (prices.isEmpty() ? "(none)" : String.join(",", prices)); // 別的商品丟掉（行為 14）
                else {
                    Files.writeString(rawDir.resolve(id + ".json"), body, StandardCharsets.UTF_8);
                    action = type.startsWith("subscription.") ? upsert(d) : "recorded";
                }
                // 處理成功才記成看過；upsert 丟例外時這個通知不算看過，Paddle 重送時再處理
                seen.add(id);
                Files.writeString(seenFile, id + "\n", StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            }
            count(action.startsWith("sub_") ? "applied" : action.split(" ")[0]);
            String line = Instant.ofEpochMilli(recv) + "\t" + id + "\t" + type + "\toccurred=" + occ + "\t" + (sid == null ? "-" : sid) + "\t" + action + "\n";
            synchronized (Paddle.class) { Files.writeString(eventsLog, line, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND); }
            log("EVENT " + line.trim());
        }
        static List<String> pricesOf(Map<String, Object> d) {
            List<String> out = new ArrayList<>();
            Object items = d == null ? null : d.get("items");
            if (items instanceof List<?> l) for (Object it : l) { Object p = get(it, "price", "id"); if (p == null) p = get(it, "price_id"); if (p != null) out.add(str(p)); }
            return out;
        }

        /** Paddle-Signature：ts=<unix>;h1=<hex>，HMAC-SHA256(secret, ts + ":" + 原始 body)。 */
        static String verify(byte[] raw, String header, long now, long tolerance) {
            if (header == null || header.isBlank()) return "MISSING_HEADER";
            String ts = null; List<byte[]> h1 = new ArrayList<>();
            for (String part : header.trim().split(";")) {
                int i = part.indexOf('='); if (i <= 0) return "MALFORMED";
                String k = part.substring(0, i).trim(), v = part.substring(i + 1).trim();
                if (k.equals("ts")) { if (!v.matches("\\d{1,12}")) return "MALFORMED"; ts = v; }
                else if (k.equals("h1") && v.matches("[0-9a-fA-F]{64}")) h1.add(HexFormat.of().parseHex(v));
            }
            if (ts == null || h1.isEmpty()) return "MALFORMED";
            if (Math.abs(now - Long.parseLong(ts)) > tolerance) return "TIMESTAMP_OUT_OF_RANGE";
            try {
                javax.crypto.Mac mac = javax.crypto.Mac.getInstance("HmacSHA256");
                mac.init(new javax.crypto.spec.SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
                mac.update((ts + ":").getBytes(StandardCharsets.US_ASCII));
                byte[] exp = mac.doFinal(raw);
                boolean ok = false; for (byte[] h : h1) ok |= MessageDigest.isEqual(exp, h);
                return ok ? "VALID" : "SIGNATURE_MISMATCH";
            } catch (Exception e) { return "ERROR"; }
        }

        // ----- 訂閱頁 → 檢查 email → 結帳 -----
        static void start(HttpExchange ex, String email) throws Exception {
            if (email == null || !emailOk(email)) { html(ex, 400, pageEmail(t("請填一個有效的 email。", "Enter a valid email address."), email)); return; }
            email = canon(email); // Paddle 存 email 時轉小寫、去空白；我方也一樣，查詢和比對才一致
            if (startLimited(ex)) return; // S5
            long t0 = System.nanoTime();
            String[] hit;
            try { hit = existing(email); }
            catch (Exception e) { log("PRECHECK error " + e.toString().replace(email, "…")); // S5：不寫 email
                html(ex, 503, pageEmail(t("現在無法向付款服務確認這個 email，請稍後再試。", "We cannot check this email with the payment service right now. Try again later."), email)); return; }
            long ms = (System.nanoTime() - t0) / 1_000_000;
            log("PRECHECK -> " + (hit == null ? "none" : hit[0] + " (" + hit[1] + ")") + " " + ms + "ms"); // S5：不寫 email
            if (hit != null) {
                // S3：有效訂閱和扣款失敗都回同一頁，不說是哪一種；細節用英文信寄到這個信箱（每個 email 60 秒 1 封、一小時 5 封）
                boolean send;
                synchronized (LicenseServer.class) { send = alreadyMailOk(email, System.currentTimeMillis()); }
                if (send) mailAlready(email, hit[0]); else log("ALREADY-MAIL throttled");
                html(ex, 409, pageBlocked(email)); // 這次有沒有寄信也不說
                return;
            }
            // 新的買家直接付款。每個請求都建新的結帳編號和 token，不沿用：同一個 email 先前的完成頁 token 不會交給只知道 email 的人
            // S5：付款前不存。結帳編號 100 位元的亂數，不會重複；token 從編號算（orderToken）
            Order o = new Order();
            o.id = "ord_" + rid(20, LOWER); o.token = orderToken(o.id); o.email = email;
            log("CHECKOUT " + o.id);
            html(ex, 200, pagePay(o));
        }
        // ----- POST /start 的限速（S5）-----
        // 每個來源（CF-Connecting-IP）每分鐘 startPerSource 次，全部合計每分鐘 startPerMinute 次。沒有 CF-Connecting-IP（本機直連）只算合計。
        // 被來源限速擋下的不算進合計，被合計擋下的也不算進來源。IP 只放記憶體、不寫進紀錄，每 10 秒清掉一分鐘前的（sweepStarts）。
        static int startPerMinute = 60, startPerSource = 5;
        static long startWindowMs = 60_000;
        static final Deque<Long> startAll = new ArrayDeque<>();
        static final Map<String, Deque<Long>> startBySource = new HashMap<>();
        static final java.util.concurrent.ScheduledExecutorService sweeper = Executors.newSingleThreadScheduledExecutor(r -> { Thread t = new Thread(r, "start-sweep"); t.setDaemon(true); return t; });
        static void trimStarts(Deque<Long> d, long now) { while (!d.isEmpty() && d.peekFirst() <= now - startWindowMs) d.removeFirst(); }
        static void sweepStarts() {
            long now = System.currentTimeMillis();
            synchronized (LicenseServer.class) {
                trimStarts(startAll, now);
                startBySource.values().removeIf(d -> { trimStarts(d, now); return d.isEmpty(); });
            }
        }
        /** 超過限速就回 429 頁（和 email 無關）並回 true；沒超過就記下這一次，回 false。 */
        static boolean startLimited(HttpExchange ex) throws IOException {
            String ip = ex.getRequestHeaders().getFirst("CF-Connecting-IP");
            ip = ip == null || ip.isBlank() ? null : ip.trim();
            long now = System.currentTimeMillis(), wait = 0; String which = null;
            synchronized (LicenseServer.class) {
                trimStarts(startAll, now);
                Deque<Long> src = ip == null ? null : startBySource.get(ip);
                if (src != null) trimStarts(src, now);
                if (src != null && src.size() >= startPerSource) { wait = src.peekFirst() + startWindowMs - now; which = "source"; }
                else if (startAll.size() >= startPerMinute) { wait = startAll.peekFirst() + startWindowMs - now; which = "total"; }
                else { startAll.addLast(now); if (ip != null) startBySource.computeIfAbsent(ip, k -> new ArrayDeque<>()).addLast(now); }
            }
            if (which == null) return false;
            long sec = Math.max(1, (wait + 999) / 1000);
            log("START-THROTTLED " + which + " retry_after=" + sec); // 不寫 IP、不寫 email
            ex.getResponseHeaders().add("Retry-After", String.valueOf(sec));
            html(ex, 429, pageEmail(t("現在送出的次數太多，請 " + sec + " 秒後再試。", "Too many requests right now. Try again in " + sec + " seconds."), null));
            return true;
        }

        // ----- 完成頁的 token（S5）-----
        static final String ORDER_ID = "ord_[a-z0-9]{20}";
        static byte[] orderKey;
        /** token＝結帳編號 + "-" + HMAC-SHA256(金鑰, 結帳編號) 的前 24 bytes（base64url，32 字）。金鑰從伺服器私鑰導出，重啟後舊的 token 照樣驗得過。 */
        static String orderToken(String id) {
            try {
                if (orderKey == null) orderKey = MessageDigest.getInstance("SHA-256").digest(concat("trunifact-order-token\n".getBytes(StandardCharsets.US_ASCII), serverKey.getEncoded()));
                javax.crypto.Mac mac = javax.crypto.Mac.getInstance("HmacSHA256");
                mac.init(new javax.crypto.spec.SecretKeySpec(orderKey, "HmacSHA256"));
                return id + "-" + b64u(Arrays.copyOf(mac.doFinal(id.getBytes(StandardCharsets.US_ASCII)), 24));
            } catch (GeneralSecurityException e) { throw new IllegalStateException(e); }
        }
        static byte[] concat(byte[] a, byte[] b) { byte[] c = Arrays.copyOf(a, a.length + b.length); System.arraycopy(b, 0, c, a.length, b.length); return c; }

        /**
         * 「這個 email 已經有訂閱」的信（S3）：一律英文。有效的訂閱說授權碼在哪裡、怎麼取消後反悔（paddle-live D18）；
         * 扣款失敗的說要更新付款方式。兩種都連到 /en/billing（轉到 Paddle 的客戶頁面）。
         */
        static void mailAlready(String email, String status) throws IOException {
            String portal = publicUrl + "/en/billing";
            writeMail("already", email, "Your Trunifact subscription", "Someone entered this email address on the Trunifact subscription page. "
                + (status.equals("past_due")
                    ? "This email address already has an Early Access subscription, and the most recent charge failed. You do not need to subscribe again. Update your payment method on Paddle's customer page:\n" + portal
                      + "\n\nYou sign in to the customer page with your email address. Paddle sends a sign-in link to this email address."
                    : "This email address already has an Early Access subscription. You do not need to subscribe again."
                      + "\n\nYour license code is in the email we sent when you subscribed. You can also enter this email address in Trunifact and activate with an 8-character verification code that we email to you."
                      + "\n\nDid you cancel earlier and now want to keep using Trunifact? Go to Paddle's customer page and select \"Don't cancel\". You do not need to subscribe again:\n" + portal)
                + "\n\nIf this was not you, you can ignore this email.");
        }
        /** 「已經有訂閱」的信能不能寄（S3）：同一個 email 間隔和每小時次數照驗證碼的設定（預設 60 秒、一小時 5 封）。能寄就記下這一次。呼叫的人要握著 LicenseServer.class。 */
        static boolean alreadyMailOk(String email, long now) {
            long cut = now - 3_600_000;
            alreadyMails.values().removeIf(d -> { while (!d.isEmpty() && d.peekFirst() <= cut) d.removeFirst(); return d.isEmpty(); }); // 只有客戶的 email 會進來，數量不超過客戶數
            Deque<Long> d = alreadyMails.computeIfAbsent(email, k -> new ArrayDeque<>());
            if (!d.isEmpty() && d.peekLast() + otpMinGapSeconds * 1000 > now) return false;
            if (d.size() >= otpMaxPerHour) return false;
            d.addLast(now);
            return true;
        }
        static final Map<String, Deque<Long>> alreadyMails = new HashMap<>(); // email（canon()）→ 一小時內寄出「已經有訂閱」信的時間
        /** 這個 email 已有不是 canceled 的訂閱就回 {狀態, 來源}；沒有回 null。先看本機，再問 Paddle。 */
        static String[] existing(String email) throws Exception {
            synchronized (LicenseServer.class) {
                for (Sub s : subs.values()) if (canon(s.email).equals(canon(email)) && !s.status.equals("canceled")) return new String[]{s.status, "local " + s.id};
            }
            return existingAtPaddle(email);
        }
        static String[] existingAtPaddle(String email) throws Exception {
            List<Object> cs = (List<Object>) call("GET", "/customers?email=" + java.net.URLEncoder.encode(email, StandardCharsets.UTF_8), null).get("data");
            for (Object c : cs) {
                String ctm = str(get(c, "id"));
                List<Object> ss = (List<Object>) call("GET", "/subscriptions?customer_id=" + ctm + "&price_id=" + priceId + "&status=" + VALID_STATUSES, null).get("data");
                String found = null;
                for (Object s : ss) { String st = str(get(s, "status")); if (found == null || st.equals("past_due")) found = st; }
                if (found != null) return new String[]{found, "paddle " + ctm};
            }
            return null;
        }

        static void thanks(HttpExchange ex, String t) throws IOException {
            Order o = orderByToken(t);
            if (o == null) { html(ex, 404, shell(t("找不到這筆訂閱", "Subscription not found"), t("<h1 class=bad>找不到這筆訂閱</h1><p>網址不完整或不正確。授權碼也會寄到你的 email。</p>",
                "<h1 class=bad>Subscription not found</h1><p>The link is incomplete or incorrect. Your license code will also be sent to your email.</p>"))); return; }
            Sub s;
            synchronized (LicenseServer.class) { s = o.sub == null ? null : subs.get(o.sub); }
            if (s != null && s.status.equals("active")) { html(ex, 200, pageThanks(s)); return; }
            if (s != null) {
                if (en()) {
                    String st = s.status.equals("canceled") ? "is cancelled" : s.status.equals("past_due") ? "has a failed payment" : "is not active (" + esc(s.status) + ")";
                    html(ex, 200, shell("Subscription status", "<h1 class=bad id=sub-status>This subscription " + st + "</h1><p>The license code is not shown. Subscription ID " + s.id + "</p>")); return;
                }
                String st = s.status.equals("canceled") ? "已取消" : s.status.equals("past_due") ? "扣款失敗" : "不是有效狀態（" + esc(s.status) + "）";
                html(ex, 200, shell("訂閱狀態", "<h1 class=bad id=sub-status>這份訂閱" + st + "</h1><p>授權碼不會顯示。訂閱編號 " + s.id + "</p>")); return;
            }
            html(ex, 200, shellRefresh(t("正在確認付款", "Confirming payment"), 2, t("<h1 id=confirming>正在確認付款</h1><p>Paddle 通知我們付款完成之後，這一頁會顯示授權碼和下載。通常幾秒鐘。</p>"
                + "<p class=meta>這一頁每 2 秒自動重新整理。也可以關掉這一頁，授權碼會寄到你付款時填的 email。</p>",
                "<h1 id=confirming>Confirming payment</h1><p>When Paddle tells us that the payment is complete, this page shows your license code and the download. This usually takes a few seconds.</p>"
                + "<p class=meta>This page reloads every 2 seconds. You can also close it; we send the license code to the email you used to pay.</p>")));
        }
        static void thanksStatus(HttpExchange ex, String t) throws IOException {
            Order o = orderByToken(t);
            if (o == null) { json(ex, 404, "{\"error\":\"not-found\"}"); return; }
            Sub s; synchronized (LicenseServer.class) { s = o.sub == null ? null : subs.get(o.sub); }
            json(ex, 200, "{\"state\":" + q(s == null ? "confirming" : s.status) + "}");
        }
        /**
         * 完成頁的 token → 結帳（S5）。簽章對、已經付款（存了）就回存的那一筆；簽章對、還沒付款就回一筆沒有存的（sub 是 null）。
         * 簽章不對回 null。S5 以前存的已付款結帳（token 是亂數）照原來的 token 找。
         */
        static Order orderByToken(String t) {
            if (t == null || t.isEmpty()) return null;
            if (t.matches(ORDER_ID + "-[A-Za-z0-9_-]{32}")) {
                String id = t.substring(0, 24);
                if (!MessageDigest.isEqual(orderToken(id).getBytes(StandardCharsets.US_ASCII), t.getBytes(StandardCharsets.US_ASCII))) return null;
                synchronized (LicenseServer.class) { Order o = orders.get(id); if (o != null) return o; }
                Order o = new Order(); o.id = id; o.token = t; return o;
            }
            synchronized (LicenseServer.class) {
                for (Order o : orders.values()) if (MessageDigest.isEqual(o.token.getBytes(StandardCharsets.US_ASCII), t.getBytes(StandardCharsets.US_ASCII))) return o;
            }
            return null;
        }

        // ----- Paddle 模式的管理請求（只在管理埠；正式環境的操作也用：取消訂閱、對帳，見 OPERATIONS.md） -----
        static void adminCancel(HttpExchange ex, String sub, String when) throws Exception {
            if (!paddleMode) { json(ex, 400, "{\"error\":\"not-paddle-mode\"}"); return; }
            String w = when == null ? "immediately" : when;
            Sub s; synchronized (LicenseServer.class) { s = sub == null ? null : subs.containsKey(sub) ? subs.get(sub) : subByPaddle(sub); }
            if (s == null || s.paddle == null || !w.matches("immediately|next_billing_period")) { json(ex, 400, "{\"error\":\"bad-request\"}"); return; }
            Map<String, Object> r = call("POST", "/subscriptions/" + s.paddle + "/cancel", "{\"effective_from\":\"" + w + "\"}");
            log("ADMIN paddle-cancel sub=" + s.id + " paddle=" + s.paddle + " " + w);
            Object sc = get(r, "data", "scheduled_change");
            json(ex, 200, "{\"sub\":" + q(s.id) + ",\"paddle\":" + q(s.paddle) + ",\"paddle_status\":" + q(str(get(r, "data", "status")))
                + ",\"scheduled_change\":" + q(sc == null ? null : get(sc, "action") + "@" + get(sc, "effective_at")) + "}");
        }
        /** 測試用：只問 Paddle（跳過本機），回結果和耗時。 */
        static void adminPrecheck(HttpExchange ex, String email) throws Exception {
            if (!paddleMode || email == null) { json(ex, 400, "{\"error\":\"bad-request\"}"); return; }
            long t0 = System.nanoTime();
            String[] r = existingAtPaddle(email.trim());
            long ms = (System.nanoTime() - t0) / 1_000_000;
            log("ADMIN precheck-paddle -> " + (r == null ? "none" : r[0]) + " " + ms + "ms");
            json(ex, 200, "{\"email\":" + q(email) + ",\"status\":" + q(r == null ? null : r[0]) + ",\"source\":" + q(r == null ? null : r[1]) + ",\"ms\":" + ms
                + ",\"would_block\":" + (r != null) + ",\"portal\":" + q(r != null && r[0].equals("past_due") ? "/billing" : null) + "}");
        }
        static void adminSync(HttpExchange ex) throws Exception {
            if (!paddleMode) { json(ex, 400, "{\"error\":\"not-paddle-mode\"}"); return; }
            json(ex, 200, "{\"sync\":" + q(worker.submit(() -> reconcile("admin")).get()) + "}");
        }
        static synchronized String stateJson() {
            StringBuilder b = new StringBuilder(",\"paddle\":{\"env\":" + q(env) + ",\"api\":" + q(BASE) + ",\"price_id\":" + q(priceId) + ",\"destination\":" + q(ntfsetId) + ",\"webhook_port\":" + webhookPort
                + ",\"portal_url\":" + q(portalUrl) + ",\"last_sync\":" + q(lastSync));
            synchronized (LicenseServer.class) { b.append(",\"start_sources\":").append(startBySource.size()).append(",\"start_last_minute\":").append(startAll.size()); } // 只有數字，不列 IP
            b.append(",\"counters\":{");
            boolean first = true;
            for (var e : counters.entrySet()) { if (!first) b.append(','); first = false; b.append(q(e.getKey())).append(':').append(e.getValue()); }
            b.append("},\"orders\":[");
            first = true;
            synchronized (LicenseServer.class) {
                for (Order o : orders.values()) {
                    if (!first) b.append(','); first = false;
                    b.append("{\"id\":").append(q(o.id)).append(",\"email\":").append(q(o.email)).append(",\"created\":").append(q(o.created))
                     .append(",\"sub\":").append(q(o.sub)).append(",\"thanks\":").append(q("/thanks?t=" + o.token)).append('}');
                }
            }
            return b.append("]}").toString();
        }

        // ----- 頁面 -----
        static String pageEmail(String err, String email) {
            if (en()) return shell("Subscribe to Early Access", "<h1>Subscribe to Early Access</h1><p>Plan: Early Access · US$5 per month" + (live ? "" : "<span id=sandbox-note> (Paddle sandbox; test cards are not charged)</span>") + "</p>"
                + (err == null ? "" : "<p class=bad id=error>" + esc(err) + "</p>")
                + "<form method=post action=/en/start><p><label>Email (we send your license code here; you also use it to pay)<br><input type=email name=email id=email required value='" + esc(email == null ? "" : email) + "'></label></p>"
                + "<button class=btn id=next>Next: payment</button></form>");
            return shell("訂閱 Early Access", "<h1>訂閱 Early Access</h1><p>方案：Early Access　US$5／月" + (live ? "" : "<span id=sandbox-note>（Paddle sandbox，測試卡不會真的收費）</span>") + "</p>"
                + (err == null ? "" : "<p class=bad id=error>" + esc(err) + "</p>")
                + "<form method=post action=/start><p><label>Email（收授權碼，也是付款用的 email）<br><input type=email name=email id=email required value='" + esc(email == null ? "" : email) + "'></label></p>"
                + "<button class=btn id=next>下一步：付款</button></form>");
        }
        /** S3：有效訂閱、扣款失敗（和 Paddle 的其他有效狀態）都是這一頁，只換 email。細節在 mailAlready() 的信裡。 */
        static String pageBlocked(String email) {
            return shell(t("已經有訂閱", "Already subscribed"), t("<h1 class=bad id=blocked>這個 email 已經有訂閱</h1><p>" + esc(email) + " 不用再訂一次。細節已寄到這個信箱。</p>"
                + "<p class=meta>沒收到的話，先看垃圾郵件匣。</p><p><a href='/checkout'>換一個 email</a></p>",
                "<h1 class=bad id=blocked>This email already has a subscription</h1><p>You do not need to subscribe again with " + esc(email) + ". We sent the details to this email address.</p>"
                + "<p class=meta>If you do not see it, check your spam folder.</p><p><a href='/en/checkout'>Use a different email</a></p>"));
        }
        static String pagePay(Order o) {
            // 正式環境不呼叫 Paddle.Environment.set（官方文件：沒有呼叫就是 production）
            String js = "window.__events=[];" + (live ? "" : "Paddle.Environment.set('sandbox');")
                + "Paddle.Initialize({token:" + jsq(clientToken) + ",eventCallback:function(e){window.__events.push({t:Date.now(),name:e.name,data:e.data});"
                + "if(e.name==='checkout.completed'){document.getElementById('st').textContent='" + t("付款已送出，正在轉到完成頁…", "Payment sent. Opening the confirmation page…") + "';location.href='" + P("/thanks") + "?t='+" + jsq(o.token) + ";}"
                + "else if(e.name==='checkout.closed'){document.getElementById('st').textContent='" + t("結帳視窗已關閉。", "The checkout window is closed.") + "';document.getElementById('reopen').style.display='inline-block';}}});"
                + "function openCo(){document.getElementById('reopen').style.display='none';Paddle.Checkout.open({items:[{priceId:" + jsq(priceId) + ",quantity:1}],"
                + "customer:{email:" + jsq(o.email) + "},customData:{order:" + jsq(o.id) + "},settings:{displayMode:'overlay',allowLogout:false," + locale() + "}});}openCo();";
            return shell(t("付款", "Payment"), t("<h1>付款</h1><p>方案：Early Access　US$5／月</p><p>Email：<b id=pay-email>", "<h1>Payment</h1><p>Plan: Early Access · US$5 per month</p><p>Email: <b id=pay-email>") + esc(o.email) + "</b></p>"
                + t("<p id=st>正在開啟 Paddle 結帳…</p><button class=btn id=reopen style='display:none' onclick='openCo()'>重新開啟結帳</button>",
                    "<p id=st>Opening Paddle checkout…</p><button class=btn id=reopen style='display:none' onclick='openCo()'>Open checkout again</button>")
                + "<script src='https://cdn.paddle.com/paddle/v2/paddle.js'></script><script>" + js + "</script>");
        }
        /**
         * Paddle 的 default payment link 指到的頁面（paddle-live F10）。官方文件（build/transactions/default-payment-link，2026-12-09 讀）：
         * 這一頁要在核准的網域並載入 Paddle.js；網址有 ?_ptxn=txn_… 時 Paddle.js 自己開結帳視窗（預設 overlay，用 Initialize 的設定）；
         * 頁面呼叫 Checkout.open() 會優先於這個參數，所以這裡不呼叫。Paddle 寄的信裡「更新付款方式」的連結也轉到這一頁。
         * 結帳完成或關閉時只改頁面上的一句話，不轉頁（這一頁可能是付款，也可能是更新付款方式，分不出來）。
         * 未確認：_ptxn 自動開的結帳會不會對 Initialize 的 eventCallback 發出 checkout.completed、checkout.closed（文件沒有明寫）。
         */
        static String pageDefaultPay(String ptxn) {
            boolean has = ptxn != null && ptxn.matches("txn_[a-z0-9]{1,64}");
            String js = "window.__events=[];" + (live ? "" : "Paddle.Environment.set('sandbox');")
                + "Paddle.Initialize({token:" + jsq(clientToken) + ",checkout:{settings:{displayMode:'overlay',allowLogout:false," + locale() + "}},eventCallback:function(e){window.__events.push({t:Date.now(),name:e.name});"
                + "var st=document.getElementById('st');if(!st)return;"
                + "if(e.name==='checkout.completed'){st.textContent='" + t("已完成。Paddle 會寄確認信到你的 email。", "Done. Paddle sends a confirmation to your email.") + "';}"
                + "else if(e.name==='checkout.closed'){st.textContent='" + t("付款視窗已關閉。要重新開啟，請再按一次信裡的連結。", "The payment window is closed. To open it again, click the link in the email again.") + "';}}});";
            String body = has
                ? t("<h1>付款</h1><p id=st>正在開啟 Paddle 的付款視窗…</p><p class=meta>付款和更新付款方式都在 Paddle 的視窗裡完成。</p>",
                    "<h1>Payment</h1><p id=st>Opening the Paddle payment window…</p><p class=meta>You pay and update your payment method in the Paddle window.</p>")
                : t("<h1>付款</h1><p id=no-txn>這一頁用來開啟 Paddle 的付款視窗，但網址裡沒有要付款的項目。要訂閱 Trunifact，請到<a href='/subscribe'>訂閱頁</a>。</p>",
                    "<h1>Payment</h1><p id=no-txn>This page opens the Paddle payment window, but the link has no item to pay for. To subscribe to Trunifact, go to the <a href='/en/subscribe'>subscription page</a>.</p>");
            return shell(t("付款", "Payment"), body + "<script src='https://cdn.paddle.com/paddle/v2/paddle.js'></script><script>" + js + "</script>");
        }
        /** 結帳視窗的語言（subscription-english D7）：英文頁 en，中文頁 zh-TW（Paddle 的語言清單沒有 zh-Hant）。 */
        static String locale() { return "locale:'" + t("zh-TW", "en") + "'"; }
        static String jsq(String s) {
            StringBuilder b = new StringBuilder("\"");
            for (char c : s.toCharArray()) { if (c < 0x20 || c == '"' || c == '\\' || c == '<' || c == '>' || c == '&' || c == '\'') b.append(String.format("\\u%04x", (int) c)); else b.append(c); }
            return b.append('"').toString();
        }

        // ----- JSON -----
        static Object get(Object o, String... path) { for (String k : path) { if (!(o instanceof Map<?, ?> m)) return null; o = m.get(k); } return o; }
        static String str(Object o) { return o == null ? null : o.toString(); }
    }
    static String shellRefresh(String title, int seconds, String body) {
        return shell(title, body).replaceFirst("<title>", "<meta http-equiv=refresh content=" + seconds + "><title>");
    }

    /** 最小的 JSON 解析器：物件→LinkedHashMap、陣列→ArrayList、數字→Double/Long、true/false/null。 */
    static final class Json {
        final String s; int i;
        Json(String s) { this.s = s; }
        static Object parse(String s) { Json j = new Json(s); Object v = j.val(); j.ws(); if (j.i != s.length()) throw new IllegalArgumentException("JSON 尾端多了東西 @" + j.i); return v; }
        void ws() { while (i < s.length() && Character.isWhitespace(s.charAt(i))) i++; }
        Object val() {
            ws(); char c = s.charAt(i);
            if (c == '{') { i++; Map<String, Object> m = new LinkedHashMap<>(); ws(); if (s.charAt(i) == '}') { i++; return m; }
                while (true) { ws(); String k = strv(); ws(); expect(':'); m.put(k, val()); ws(); if (s.charAt(i) == ',') { i++; continue; } expect('}'); return m; } }
            if (c == '[') { i++; List<Object> l = new ArrayList<>(); ws(); if (s.charAt(i) == ']') { i++; return l; }
                while (true) { l.add(val()); ws(); if (s.charAt(i) == ',') { i++; continue; } expect(']'); return l; } }
            if (c == '"') return strv();
            if (s.startsWith("true", i)) { i += 4; return Boolean.TRUE; }
            if (s.startsWith("false", i)) { i += 5; return Boolean.FALSE; }
            if (s.startsWith("null", i)) { i += 4; return null; }
            int st = i; while (i < s.length() && "+-0123456789.eE".indexOf(s.charAt(i)) >= 0) i++;
            String n = s.substring(st, i); if (n.isEmpty()) throw new IllegalArgumentException("JSON 不認得的字 @" + st);
            return n.matches("-?\\d+") ? (Object) Long.parseLong(n) : (Object) Double.parseDouble(n);
        }
        void expect(char c) { if (s.charAt(i) != c) throw new IllegalArgumentException("JSON 要 " + c + " @" + i); i++; }
        String strv() {
            expect('"'); StringBuilder b = new StringBuilder();
            while (true) { char c = s.charAt(i++);
                if (c == '"') return b.toString();
                if (c != '\\') { b.append(c); continue; }
                char e = s.charAt(i++);
                switch (e) { case 'n' -> b.append('\n'); case 't' -> b.append('\t'); case 'r' -> b.append('\r'); case 'b' -> b.append('\b'); case 'f' -> b.append('\f');
                    case 'u' -> { b.append((char) Integer.parseInt(s.substring(i, i + 4), 16)); i += 4; } default -> b.append(e); }
            }
        }
    }

    // ---------- 工具 ----------
    /** 從簡單的 JSON 物件取一個字串欄位；不是字串或沒有就回 null。 */
    static String jstr(String body, String key) {
        if (body == null || !body.trim().startsWith("{")) return null;
        Matcher m = Pattern.compile("\"" + Pattern.quote(key) + "\"\\s*:\\s*\"([^\"\\\\]*)\"").matcher(body);
        return m.find() ? m.group(1) : null;
    }
    static String esc(String s) { return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("'", "&#39;").replace("\"", "&quot;"); }
    static Map<String, String> parse(String qs) {
        Map<String, String> m = new HashMap<>();
        if (qs == null || qs.isEmpty()) return m;
        for (String kv : qs.split("&")) {
            int i = kv.indexOf('=');
            try { if (i > 0) m.put(URLDecoder.decode(kv.substring(0, i), StandardCharsets.UTF_8), URLDecoder.decode(kv.substring(i + 1), StandardCharsets.UTF_8)); }
            catch (IllegalArgumentException e) { /* 編碼壞掉的欄位略過 */ }
        }
        return m;
    }
    static void redirect(HttpExchange ex, String loc) throws IOException { redirect(ex, 303, loc); }
    static void redirect(HttpExchange ex, int code, String loc) throws IOException { ex.getResponseHeaders().add("Location", loc); ex.sendResponseHeaders(code, -1); ex.close(); }
    static void html(HttpExchange ex, int code, String body) throws IOException { send(ex, code, "text/html; charset=utf-8", body); }
    static void json(HttpExchange ex, int code, String body) throws IOException { send(ex, code, "application/json", body); }
    static void text(HttpExchange ex, int code, String body) throws IOException { send(ex, code, "text/plain; charset=utf-8", body); }
    /** 可以用 HEAD 問的路徑（subscribe-page-demo F1，已去掉 /en）：選方案頁、結帳頁、付款頁、說明頁和它的圖、首頁截圖。POST、/api/、/thanks、/billing、下載安裝檔不在內。 */
    static final Pattern HEAD_OK = Pattern.compile("/|/subscribe|/checkout|/pay|/download/help|/download/help/[^/]+|/about/[^/]+");
    /** 送出內容；HEAD 請求只送標頭（Content-Length 照 GET 的長度），不送內容（F2）。 */
    static void out(HttpExchange ex, int code, byte[] b) throws IOException {
        if (ex.getRequestMethod().equals("HEAD")) { ex.getResponseHeaders().set("Content-Length", String.valueOf(b.length)); ex.sendResponseHeaders(code, -1); ex.close(); return; }
        ex.sendResponseHeaders(code, b.length);
        try (OutputStream o = ex.getResponseBody()) { o.write(b); }
    }
    static void send(HttpExchange ex, int code, String type, String body) throws IOException {
        byte[] b = body.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().add("Content-Type", type);
        ex.getResponseHeaders().add("Cache-Control", "no-store");
        ex.getResponseHeaders().add("Referrer-Policy", "no-referrer"); // 付款完成頁網址裡的 token 不經 Referer 外洩
        out(ex, code, b);
    }
}
