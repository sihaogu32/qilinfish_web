# 訂閱伺服器的容器（paddle-live PL5，規格行為 1）。
# build context 是 license-server（compose.yml 的 build.context: ..）。
# 只送 LicenseServer.java、assets/（說明頁的截圖）和這個資料夾的腳本；data/（含私鑰）由 Dockerfile.dockerignore 擋在外面。

# ---- 1. 用 JDK 編譯單檔伺服器 ----
FROM eclipse-temurin:21-jdk AS build
WORKDIR /src
COPY . .
# assets/ 不存在時建一個空的，下一段的 COPY 才不會失敗
RUN mkdir -p assets && javac -encoding UTF-8 -d /out LicenseServer.java

# ---- 2. 執行：JRE 21 ----
FROM eclipse-temurin:21-jre
# socat：把主埠和通知埠從 127.0.0.1 轉到容器網路（管理埠不轉）。curl、openssl：備份、還原、管理請求。
RUN apt-get update \
 && apt-get install -y --no-install-recommends socat curl openssl ca-certificates \
 && rm -rf /var/lib/apt/lists/* \
 && useradd --uid 10001 --no-create-home --shell /usr/sbin/nologin trunifact \
 && mkdir -p /data /app /out \
 && chown trunifact:trunifact /data /out
COPY --from=build /out/ /app/
# 伺服器從工作資料夾旁的 assets/ 讀說明頁的截圖（單檔執行時是 LicenseServer.java 旁邊）
COPY --from=build /src/assets/ /app/assets/
COPY --from=build /src/deploy/entrypoint.sh /src/deploy/backup.sh /src/deploy/restore.sh /src/deploy/key-copy.sh /app/
RUN chmod 755 /app/entrypoint.sh /app/backup.sh /app/restore.sh /app/key-copy.sh
WORKDIR /app
USER trunifact
# 容器網路上只有這兩個埠：8080 → 主埠，8081 → 通知埠
EXPOSE 8080 8081
VOLUME ["/data"]
ENTRYPOINT ["/app/entrypoint.sh"]
CMD ["--mode", "fake"]
