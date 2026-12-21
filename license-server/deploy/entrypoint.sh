#!/bin/bash
# 容器的啟動腳本（paddle-live PL5）。
# 伺服器只綁 127.0.0.1。這裡用 socat 把兩個埠轉到容器網路，tunnel 只連得到這兩個：
#   容器的 8080 → 127.0.0.1:主埠（訂閱頁、結帳、完成頁、/download、app 的請求）
#   容器的 8081 → 127.0.0.1:主埠+1（Paddle 通知）
# 管理埠不轉，只能在容器裡用 127.0.0.1 連（OPERATIONS.md「管理請求」）。compose.yml 用 --admin-port 固定成 18082，
# 不跟著主埠變。
# 伺服器或任一個 socat 結束時，整個容器結束（不留半活的容器），由 restart 政策重啟。
# 參數原樣交給伺服器；--port 和 --data 由這裡給。
# 主埠讀環境變數 MAIN_PORT（沒有設就是 18080；compose.yml 和範本都沒有設它）。通知埠是主埠+1。
# 改 MAIN_PORT 時，主埠和主埠+1 都不能是 18082（管理埠）；例如 MAIN_PORT=18081 會讓通知埠和管理埠相同，伺服器起不來。
set -u
MAIN_PORT="${MAIN_PORT:-18080}"
HOOK_PORT=$((MAIN_PORT + 1))

pids=()
stop_all() {
  for p in "${pids[@]}"; do kill -TERM "$p" 2>/dev/null; done
  wait 2>/dev/null
}
trap 'echo "entrypoint: 收到停止訊號"; stop_all; exit 0' TERM INT

socat TCP-LISTEN:8080,fork,reuseaddr "TCP:127.0.0.1:${MAIN_PORT}" & pids+=($!)
socat TCP-LISTEN:8081,fork,reuseaddr "TCP:127.0.0.1:${HOOK_PORT}" & pids+=($!)
java -XX:MaxRAMPercentage=75 -cp /app LicenseServer --port "$MAIN_PORT" --data /data "$@" & pids+=($!)

wait -n
code=$?
echo "entrypoint: 伺服器或轉埠的程序結束了（exit ${code}），停止整個容器"
stop_all
[ "$code" -eq 0 ] && code=1
exit "$code"
