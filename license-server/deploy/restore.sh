#!/bin/bash
# 從 R2 還原訂閱狀態（paddle-live PL5，規格行為 17，D20、D21）。
# 先停訂閱伺服器，再執行：docker compose --profile tools run --rm -T restore <物件名稱|latest>
# （見 OPERATIONS.md「還原」）。還原前要從標準輸入輸入 yes，所以 docker run 要加 -i。
#
# 做的事：
#   1. 下載加密檔和 <名稱>.sha256，比對加密檔的 SHA-256。
#   2. 用 BACKUP_PASSPHRASE 解密（看 openssl 的結束碼；密語錯時不留下解出來的檔案）、解包，逐檔比對 SHA256SUMS。
#      備份裡要有清單 MANIFEST（backup.sh 寫的），裡面的物件名稱（object=）要和下載的物件名稱相同，
#      建立時間（created=）的格式要對。不是就停止（L6：擋下「舊備份換新名字」）。這一版之前做的備份沒有 MANIFEST，不能還原。
#   3. 檢查 /data 已經有私鑰 keys/server-private.pk8，而且備份裡的公鑰和 /data 的公鑰相同。
#      沒有私鑰時停止：伺服器會產生新的金鑰對，已經發出去的安裝檔全部驗不過（先用 key-copy.sh 放回私鑰）。
#   4. 印出備份的建立時間和距今多久，提示「貯體裡最新的備份應該是昨天 03:15 前後的」，
#      從標準輸入讀到 yes 才繼續。其他輸入或沒有輸入：停止。
#   5. 把 /data 現在的狀態搬到 /data/pre-restore-<時間>/（不刪），再放進備份的狀態（MANIFEST 不放進去）。放到一半失敗就搬回去。
#   第 1 到 4 步停止時，/data 不改，回 1。
#
# 環境變數：R2_ENDPOINT、R2_BACKUP_BUCKET、R2_ACCESS_KEY_ID、R2_SECRET_ACCESS_KEY、BACKUP_PASSPHRASE
#   選用：DATA_DIR（預設 /data）、BACKUP_PREFIX（預設 trunifact/）
set -u
set -o pipefail
umask 077

DATA_DIR="${DATA_DIR:-/data}"
PREFIX="${BACKUP_PREFIX:-trunifact/}"
ITER=600000

fail() { echo "還原失敗：$1" >&2; exit 1; }

[ $# -eq 1 ] || fail "用法：restore.sh <物件名稱，例如 trunifact-state-20261209T031500Z.tar.gz.enc | latest>"
for v in R2_ENDPOINT R2_BACKUP_BUCKET R2_ACCESS_KEY_ID R2_SECRET_ACCESS_KEY BACKUP_PASSPHRASE; do
  [ -n "${!v:-}" ] || fail "缺環境變數 $v"
done
[ -d "$DATA_DIR" ] && [ -w "$DATA_DIR" ] || fail "$DATA_DIR 不存在或不能寫"

s3() {
  local method="$1" path="$2"; shift 2
  printf 'user = "%s:%s"\n' "$R2_ACCESS_KEY_ID" "$R2_SECRET_ACCESS_KEY" |
    curl -sS --fail --connect-timeout 15 --max-time 300 --aws-sigv4 "aws:amz:auto:s3" -K - \
      -X "$method" "$@" "${R2_ENDPOINT%/}/${R2_BACKUP_BUCKET}/${path}"
}

tmp=$(mktemp -d) || fail "mktemp 失敗"
trap 'rm -rf "$tmp"' EXIT

# 0. 要還原哪一份
name="$1"
if [ "$name" = "latest" ]; then
  list=$(s3 GET "?list-type=2&prefix=${PREFIX}") || fail "列出貯體失敗"
  name=$(printf '%s' "$list" | grep -o '<Key>[^<]*\.tar\.gz\.enc</Key>' | sed 's/<[^>]*>//g' | sort | tail -n 1)
  name="${name#"$PREFIX"}"
  [ -n "$name" ] || fail "貯體裡沒有備份（前綴 $PREFIX）"
  # ListObjectsV2 一次最多回 1000 個；貯體設了保存期限（OPERATIONS.md），不會超過
fi
case "$name" in
  trunifact-state-*.tar.gz.enc) ;;
  *) fail "物件名稱不對：$name" ;;
esac
key="${PREFIX}${name}"
echo "還原 ${R2_BACKUP_BUCKET}/${key}"

# 1. 下載、比對加密檔
s3 GET "$key" -o "$tmp/$name" || fail "下載加密檔失敗"
s3 GET "$key.sha256" -o "$tmp/$name.sha256" || fail "下載 .sha256 失敗"
want=$(cut -d' ' -f1 "$tmp/$name.sha256")
got=$(sha256sum "$tmp/$name" | cut -d' ' -f1)
[ -n "$want" ] && [ "$want" = "$got" ] || fail "加密檔的 SHA-256 不同（檔案壞了或被換過）"

# 2. 解密、解包、逐檔比對。密語錯時 openssl 回非零，解出來的檔案在暫存資料夾，結束時刪掉。
openssl enc -d -aes-256-cbc -pbkdf2 -iter "$ITER" -md sha256 -pass env:BACKUP_PASSPHRASE \
  -in "$tmp/$name" -out "$tmp/state.tar.gz" 2>/dev/null || { rm -f "$tmp/state.tar.gz"; fail "解密失敗（密語不對，或檔案壞了）"; }
mkdir "$tmp/x" || fail "建不了暫存資料夾"
tar -C "$tmp/x" -xzf "$tmp/state.tar.gz" || fail "解包失敗"
[ -f "$tmp/x/SHA256SUMS" ] || fail "備份裡沒有 SHA256SUMS"
(cd "$tmp/x" && sha256sum --quiet -c SHA256SUMS) || fail "備份裡的檔案和 SHA256SUMS 對不上"
[ ! -e "$tmp/x/keys/server-private.pk8" ] || fail "備份裡不該有私鑰"

# 2b. 清單（L6）：加密檔裡的物件名稱要和下載的物件名稱相同。不同代表有人把別份備份換了名字放進貯體。
[ -f "$tmp/x/MANIFEST" ] || fail "備份裡沒有 MANIFEST（舊版 backup.sh 做的備份，或檔案被換過），/data 沒有改"
m_object=$(sed -n 's/^object=//p' "$tmp/x/MANIFEST")
m_created=$(sed -n 's/^created=//p' "$tmp/x/MANIFEST")
[ "$m_object" = "$name" ] || fail "備份裡記的物件名稱是 ${m_object:-（空的）}，下載的是 $name：有人把別份備份換了名字，停止，/data 沒有改"
case "$m_created" in
  [0-9][0-9][0-9][0-9][0-1][0-9][0-3][0-9]T[0-2][0-9][0-5][0-9][0-5][0-9]Z) ;;
  *) fail "MANIFEST 的建立時間格式不對：${m_created:-（空的）}" ;;
esac
c_iso="${m_created:0:4}-${m_created:4:2}-${m_created:6:2} ${m_created:9:2}:${m_created:11:2}:${m_created:13:2}"
c_epoch=$(date -u -d "$c_iso" +%s) || fail "讀不懂 MANIFEST 的建立時間：$m_created"
age=$(( $(date +%s) - c_epoch ))

# 3. 私鑰和公鑰
[ -f "$DATA_DIR/keys/server-private.pk8" ] || fail "$DATA_DIR/keys/server-private.pk8 不存在。先用 key-copy.sh restore 放回私鑰（OPERATIONS.md），再還原狀態。"
if [ -f "$tmp/x/keys/server-public.b64" ]; then
  cmp -s "$tmp/x/keys/server-public.b64" "$DATA_DIR/keys/server-public.b64" || fail "備份的公鑰和 $DATA_DIR 的公鑰不同：私鑰不是同一把，停止"
fi

# 3b. 操作人確認（L6）：印出建立時間和距今多久，從標準輸入讀 yes 才繼續。
echo "這份備份建立於 ${c_iso} UTC，距今 $((age / 86400)) 天 $((age % 86400 / 3600)) 小時 $((age % 3600 / 60)) 分。"
echo "貯體裡最新的備份應該是昨天 03:15 前後的。建立時間比你預期的舊，就不要繼續。"
printf '要用這份備份蓋掉 %s 嗎？輸入 yes 繼續：' "$DATA_DIR"
ans=""
read -r ans || true
echo
[ "$ans" = "yes" ] || fail "沒有確認（輸入的是「${ans}」），/data 沒有改"

# 4. 搬開現在的狀態，放進備份的狀態
aside="$DATA_DIR/pre-restore-$(date -u +%Y%m%dT%H%M%SZ)"
mkdir "$aside" || fail "建不了 $aside"
moved=()
for p in "$DATA_DIR"/* "$DATA_DIR"/.[!.]*; do
  [ -e "$p" ] || continue
  b=$(basename "$p")
  case "$b" in keys|downloads|pre-restore-*) continue ;; esac
  mv "$p" "$aside/" || fail "搬不動 $b（已搬開的在 $aside）"
  moved+=("$b")
done
rollback() {
  local p b
  echo "放進備份時失敗，搬回原本的狀態" >&2
  for p in "$tmp/x"/*; do b=$(basename "$p"); case "$b" in keys|SHA256SUMS|MANIFEST) continue ;; esac; rm -rf "${DATA_DIR:?}/$b"; done
  for b in "${moved[@]}"; do mv "$aside/$b" "$DATA_DIR/" || echo "警告：$b 留在 $aside" >&2; done
  rmdir "$aside" 2>/dev/null
}
n=0
for p in "$tmp/x"/* "$tmp/x"/.[!.]*; do
  [ -e "$p" ] || continue
  b=$(basename "$p")
  case "$b" in keys|SHA256SUMS|MANIFEST) continue ;; esac
  cp -a "$p" "$DATA_DIR/" || { rollback; fail "複製 $b 失敗"; }
  n=$((n + 1))
done
files=$(wc -l < "$tmp/x/SHA256SUMS")
echo "還原完成：$name（${files} 個檔案，${n} 個項目放回 $DATA_DIR）。原本的狀態搬到 $aside。"
echo "接著：啟動伺服器，照 OPERATIONS.md 確認啟用的安裝拿得到使用憑證，並寫信給受影響的買家。"
exit 0
