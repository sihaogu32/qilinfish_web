#!/bin/bash
# 私鑰的加密副本（paddle-live PL5，規格行為 15，D5、D20）。開賣前做一次，之後私鑰不變就不用再做。
# 在訂閱伺服器的映像裡執行（見 OPERATIONS.md「私鑰的加密副本」）：
#
#   做副本：key-copy.sh make
#     讀 /data/keys/ 的私鑰和公鑰，打包加上 SHA256SUMS，用你輸入的密語加密成一個檔案：
#     /out/trunifact-key-<日期>.enc。做完立刻解密一次，確認私鑰的 SHA-256 相同。
#     這個檔案由使用者存在 VPS 以外的兩個地方；腳本不上傳到任何地方。
#   放回私鑰：key-copy.sh restore /out/<檔名>
#     換一台 VPS、或 volume 整個不見時用。只在 /data/keys/ 沒有私鑰時才放；已經有就停止。
#
# 密語：預設在終端機輸入兩次（不顯示）。測試時可以用環境變數 KEY_COPY_PASSPHRASE。
# 密語不要和 BACKUP_PASSPHRASE 相同，也不要存在 VPS 上。
set -u
set -o pipefail
umask 077

DATA_DIR="${DATA_DIR:-/data}"
OUT_DIR="${OUT_DIR:-/out}"
ITER=600000
fail() { echo "停止：$1" >&2; exit 1; }

ask_pass() { # $1 = 要不要輸入兩次
  if [ -n "${KEY_COPY_PASSPHRASE:-}" ]; then KEYPASS="$KEY_COPY_PASSPHRASE"; return; fi
  [ -t 0 ] || fail "沒有終端機可以輸入密語（docker compose run 要有 -it，或設 KEY_COPY_PASSPHRASE）"
  read -r -s -p "私鑰副本的密語：" KEYPASS; echo
  [ "${#KEYPASS}" -ge 16 ] || fail "密語至少 16 個字元"
  if [ "$1" = twice ]; then
    local again; read -r -s -p "再輸入一次：" again; echo
    [ "$KEYPASS" = "$again" ] || fail "兩次輸入的密語不同"
  fi
}

tmp=$(mktemp -d) || fail "mktemp 失敗"
trap 'rm -rf "$tmp"' EXIT

case "${1:-}" in
  make)
    pk="$DATA_DIR/keys/server-private.pk8"; pub="$DATA_DIR/keys/server-public.b64"
    [ -f "$pk" ] && [ -f "$pub" ] || fail "$DATA_DIR/keys/ 沒有私鑰和公鑰"
    [ -d "$OUT_DIR" ] && [ -w "$OUT_DIR" ] || fail "$OUT_DIR 不存在或不能寫"
    ask_pass twice
    mkdir "$tmp/keys" && cp -p "$pk" "$pub" "$tmp/keys/" || fail "複製金鑰失敗"
    (cd "$tmp" && sha256sum keys/server-private.pk8 keys/server-public.b64 > SHA256SUMS) || fail "算 SHA-256 失敗"
    tar -C "$tmp" -czf "$tmp/key.tar.gz" keys SHA256SUMS || fail "打包失敗"
    out="$OUT_DIR/trunifact-key-$(date -u +%Y%m%d).enc"
    [ ! -e "$out" ] || fail "$out 已經存在，不覆蓋"
    KEYPASS="$KEYPASS" openssl enc -aes-256-cbc -pbkdf2 -iter "$ITER" -md sha256 -salt -pass env:KEYPASS \
      -in "$tmp/key.tar.gz" -out "$tmp/out.enc" || fail "加密失敗"
    # 立刻解密一次確認
    mkdir "$tmp/check" || fail "建不了檢查資料夾"
    KEYPASS="$KEYPASS" openssl enc -d -aes-256-cbc -pbkdf2 -iter "$ITER" -md sha256 -pass env:KEYPASS -in "$tmp/out.enc" |
      tar -C "$tmp/check" -xzf - || fail "做好的副本解不開"
    cmp -s "$tmp/check/keys/server-private.pk8" "$pk" || fail "副本裡的私鑰和原本的不同"
    mv "$tmp/out.enc" "$out" || fail "寫不進 $out"
    echo "做好了：$out（$(stat -c %s "$out") bytes）"
    echo "私鑰 SHA-256：$(sha256sum "$pk" | cut -d' ' -f1)（記下來，之後可以比對）"
    echo "接著：把這個檔案下載到 VPS 以外的兩個地方，再刪掉 VPS 上的這一份（OPERATIONS.md）。"
    ;;
  restore)
    f="${2:-}"; [ -f "$f" ] || fail "用法：key-copy.sh restore <副本檔>"
    [ ! -e "$DATA_DIR/keys/server-private.pk8" ] || fail "$DATA_DIR/keys/server-private.pk8 已經存在，不覆蓋"
    ask_pass once
    KEYPASS="$KEYPASS" openssl enc -d -aes-256-cbc -pbkdf2 -iter "$ITER" -md sha256 -pass env:KEYPASS \
      -in "$f" -out "$tmp/key.tar.gz" 2>/dev/null || fail "解密失敗（密語不對，或檔案壞了）"
    mkdir "$tmp/x" && tar -C "$tmp/x" -xzf "$tmp/key.tar.gz" || fail "解包失敗"
    (cd "$tmp/x" && sha256sum --quiet -c SHA256SUMS) || fail "副本裡的金鑰和 SHA256SUMS 對不上"
    mkdir -p "$DATA_DIR/keys" || fail "建不了 $DATA_DIR/keys"
    cp -p "$tmp/x/keys/server-private.pk8" "$tmp/x/keys/server-public.b64" "$DATA_DIR/keys/" || fail "放回金鑰失敗"
    echo "已放回私鑰和公鑰到 $DATA_DIR/keys/。私鑰 SHA-256：$(sha256sum "$DATA_DIR/keys/server-private.pk8" | cut -d' ' -f1)"
    ;;
  *) fail "用法：key-copy.sh make | key-copy.sh restore <副本檔>" ;;
esac
exit 0
