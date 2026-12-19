#!/bin/bash
# 訂閱狀態的每日備份（paddle-live PL5，規格行為 16，D20、F4、F6）。
# 在訂閱伺服器的映像裡執行：docker compose --profile tools run --rm backup（見 OPERATIONS.md「每日備份」）。
#
# 做的事：
#   1. 把 /data 的狀態複製到暫存資料夾。不含私鑰 keys/server-private.pk8（D5：私鑰另外加密保存一次）、
#      不含 downloads/（安裝檔放 R2，不是狀態）、不含還原時留下的 pre-restore-*/、
#      不含 requests.log 和 requests.log.1、.2…（一般請求的紀錄，S6：不備份）。
#      server.log 和 server.log.1、.2…（重要的事）要備份。伺服器滿 50 MB 時用改名換檔
#      （server.log → server.log.1 → .2 …），所以這一組另外複製：複製前後比對每個檔名對到的檔案（inode），
#      不同就代表複製途中換檔了，整組重新複製（最多 3 次）。複製途中檔案不見也算換檔，重試，不算失敗。
#   2. 寫清單 MANIFEST：物件名稱（object=）和建立時間（created=，UTC）。restore.sh 拿它比對下載的物件名稱，
#      並在還原前印出建立時間（L6）。這一版之前做的備份沒有 MANIFEST，restore.sh 不還原。
#      每個檔案（含 MANIFEST）的 SHA-256 寫進 SHA256SUMS，和狀態一起打包（tar.gz）。
#   3. openssl 加密（AES-256-CBC，PBKDF2），密語從環境變數 BACKUP_PASSPHRASE 讀。
#      openssl enc 不支援有驗證的加密模式（GCM），所以完整性靠兩層：
#      包在加密檔裡的 SHA256SUMS（還原時逐檔比對），和另一個物件 <名稱>.sha256（下載後先比對加密檔本身）。
#   4. 先在本機解密一次確認打得開，再上傳到不公開的 R2 貯體 R2_BACKUP_BUCKET（S3 API）。
#   5. 任何一步失敗：回非零，刪掉暫存檔；加密檔已經上傳而 .sha256 沒上傳成功時，刪掉已上傳的加密檔。
#
# 環境變數（只放名稱，值不寫進檔案、不印出）：
#   R2_ENDPOINT、R2_BACKUP_BUCKET、R2_ACCESS_KEY_ID、R2_SECRET_ACCESS_KEY、BACKUP_PASSPHRASE
#   選用：DATA_DIR（預設 /data）、BACKUP_PREFIX（預設 trunifact/）
set -u
set -o pipefail
umask 077

DATA_DIR="${DATA_DIR:-/data}"
PREFIX="${BACKUP_PREFIX:-trunifact/}"
ITER=600000
t0=$(date +%s)

fail() { echo "備份失敗：$1" >&2; exit 1; }

for v in R2_ENDPOINT R2_BACKUP_BUCKET R2_ACCESS_KEY_ID R2_SECRET_ACCESS_KEY BACKUP_PASSPHRASE; do
  [ -n "${!v:-}" ] || fail "缺環境變數 $v"
done
[ -d "$DATA_DIR" ] || fail "找不到資料夾 $DATA_DIR"
[ -f "$DATA_DIR/keys/server-private.pk8" ] || fail "$DATA_DIR 不像訂閱伺服器的資料夾（沒有 keys/server-private.pk8）"

# S3 請求。帳密從標準輸入交給 curl（-K -），不出現在指令列。
s3() {
  local method="$1" key="$2"; shift 2
  printf 'user = "%s:%s"\n' "$R2_ACCESS_KEY_ID" "$R2_SECRET_ACCESS_KEY" |
    curl -sS --fail --connect-timeout 15 --max-time 300 --aws-sigv4 "aws:amz:auto:s3" -K - \
      -X "$method" "$@" "${R2_ENDPOINT%/}/${R2_BACKUP_BUCKET}/${key}"
}

tmp=$(mktemp -d) || fail "mktemp 失敗"
uploaded=""
cleanup() {
  rm -rf "$tmp"
  if [ -n "$uploaded" ]; then
    s3 DELETE "$uploaded" -o /dev/null && echo "已刪除上傳到一半的物件 $uploaded" >&2 \
      || echo "警告：刪不掉已上傳的物件 $uploaded，請手動刪除" >&2
  fi
}
trap cleanup EXIT

# 1. 複製狀態（逐檔複製，不用 tar 直接讀執行中的資料夾：server.log 正在變長時 tar 會回錯誤碼）
stage="$tmp/state"
mkdir -p "$stage" || fail "建不了暫存資料夾"
count=0
while IFS= read -r -d '' f; do
  rel="${f#./}"
  mkdir -p "$stage/$(dirname "$rel")" || fail "建不了 $(dirname "$rel")"
  cp -p "$DATA_DIR/$rel" "$stage/$rel" || fail "複製 $rel 失敗"
  count=$((count + 1))
done < <(cd "$DATA_DIR" && find . \( -path ./keys/server-private.pk8 -o -path ./downloads -o -path './pre-restore-*' \
  -o -path ./requests.log -o -path './requests.log.*' -o -path ./server.log -o -path './server.log.*' \) -prune -o -type f -print0)

# server.log 這一組：每個檔名對到哪一個檔案（inode）。只是變長不會改變；換檔（改名）一定會改變。
logmap() { (cd "$DATA_DIR" && for f in server.log server.log.*; do [ -f "$f" ] && stat -c '%n %i' -- "$f"; done) 2>/dev/null; }
copylogs() {
  rm -f "$stage"/server.log "$stage"/server.log.*
  logcount=0
  local f
  for f in "$DATA_DIR"/server.log "$DATA_DIR"/server.log.*; do
    [ -f "$f" ] || continue
    cp -p "$f" "$stage/" 2>"$tmp/cp.err" || return 1
    logcount=$((logcount + 1))
  done
}
logs_ok=""
for try in 1 2 3; do
  before=$(logmap)
  if copylogs; then copied=1; else copied=""; fi
  after=$(logmap)
  if [ "$before" = "$after" ]; then
    # 沒有換檔，複製卻失敗：是別的原因（例如暫存空間不夠），整次備份失敗
    [ -n "$copied" ] || fail "複製 server.log 失敗：$(cat "$tmp/cp.err" 2>/dev/null)"
    logs_ok=1
    break
  fi
  echo "server.log 在複製途中換檔了，整組重新複製（第 $try 次）" >&2
  sleep 1
done
[ -n "$logs_ok" ] || fail "server.log 連續 3 次在複製途中換檔"
count=$((count + logcount))
[ "$count" -gt 0 ] || fail "沒有可以備份的檔案"
[ ! -e "$stage/keys/server-private.pk8" ] || fail "私鑰不該在備份裡"

# 2. 清單（在加密檔裡面）：物件名稱和建立時間。還原時拿來比對下載的物件名稱，擋下「舊備份換新名字」（L6）。
ts=$(date -u +%Y%m%dT%H%M%SZ)
name="trunifact-state-${ts}.tar.gz.enc"
printf 'object=%s\ncreated=%s\n' "$name" "$ts" > "$stage/MANIFEST" || fail "寫 MANIFEST 失敗"

# 逐檔雜湊（含 MANIFEST），打包
(cd "$stage" && find . -type f -print0 | sort -z | xargs -0 sha256sum > "$tmp/SHA256SUMS") || fail "算 SHA-256 失敗"
mv "$tmp/SHA256SUMS" "$stage/SHA256SUMS" || fail "寫 SHA256SUMS 失敗"
tar -C "$stage" -czf "$tmp/state.tar.gz" . || fail "tar 打包失敗"

# 3. 加密
enc="$tmp/$name"
openssl enc -aes-256-cbc -pbkdf2 -iter "$ITER" -md sha256 -salt -pass env:BACKUP_PASSPHRASE \
  -in "$tmp/state.tar.gz" -out "$enc" || fail "openssl 加密失敗"
rm -f "$tmp/state.tar.gz"

# 4. 先在本機解密一次，確認打得開、內容完整
openssl enc -d -aes-256-cbc -pbkdf2 -iter "$ITER" -md sha256 -pass env:BACKUP_PASSPHRASE -in "$enc" | tar -tzf - > /dev/null \
  || fail "加密檔解不開（本機檢查）"

size=$(stat -c %s "$enc") || fail "讀不到加密檔大小"
sum=$(sha256sum "$enc" | cut -d' ' -f1) || fail "算加密檔 SHA-256 失敗"
printf '%s  %s\n' "$sum" "$name" > "$tmp/$name.sha256" || fail "寫 .sha256 失敗"

# 5. 上傳：加密檔、再 .sha256。S3 的 PUT 成功才出現物件，不會有寫一半的物件。
key="${PREFIX}${name}"
s3 PUT "$key" -T "$enc" -H "Content-Type: application/octet-stream" -o /dev/null || fail "上傳加密檔失敗（$key）"
uploaded="$key"
s3 PUT "$key.sha256" -T "$tmp/$name.sha256" -H "Content-Type: text/plain" -o /dev/null || fail "上傳 .sha256 失敗（$key.sha256）"
remote=$(s3 HEAD "$key" -I 2>/dev/null | tr -d '\r' | awk -F': ' 'tolower($1)=="content-length"{print $2}')
[ "$remote" = "$size" ] || fail "上傳後的大小不同（本機 $size，R2 ${remote:-讀不到}）"
uploaded=""

echo "備份完成：${R2_BACKUP_BUCKET}/${key}，${count} 個檔案，加密檔 ${size} bytes，SHA-256 ${sum}，$(( $(date +%s) - t0 )) 秒"
exit 0
