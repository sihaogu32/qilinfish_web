# 發版：把做好的安裝檔上傳到 Cloudflare R2。
# 2026-12-21 從 CompanyofOne 的 tools\installer\release.ps1 搬來（boundary-cleanup WC1，D5）；原本是 CompanyofOne paddle-live PL5 做的。
# 安裝檔在 CompanyofOne 用 tools\installer\build.ps1 做；上傳在這個專案做。
# 用法（在 Windows 電腦上，這個 repo 的根目錄）：
#   powershell -NoProfile -ExecutionPolicy Bypass -File license-server\deploy\release.ps1 [-Exe <安裝檔>] [-DryRun]
#
# 帳密讀同一個資料夾的 release.env（照 release.env.example 複製，一行一個 名稱=值，不加引號；不進版控）：
#   R2_ENDPOINT（例如 https://<帳號 ID>.r2.cloudflarestorage.com）、R2_BUCKET（安裝檔的公開貯體）、
#   R2_ACCESS_KEY_ID、R2_SECRET_ACCESS_KEY
# release.env 沒有寫（或留空）的名稱，才用視窗裡同名的環境變數。帳密不放在指令列、不印出。
# 沒有 -Exe 時，找旁邊 CompanyofOne repo 的 app\target\installer\out 裡最新的 Trunifact-*.exe。
# 同名的物件已經在貯體裡時拒絕（回 2），不覆蓋已發行的版本。
# 成功時印出公開網址：放進 VPS 上 deploy\.env 的 RELEASE_URL（伺服器的 --release-url）。
# -DryRun：只檢查帳密有沒有填、檔案和檔名，不連網路。
param(
  [string]$Exe = '',
  [string]$PublicBase = 'https://download.qilinfish.com',
  [switch]$DryRun
)
$ErrorActionPreference = 'Stop'
function Fail([string]$m, [int]$code = 1) { Write-Output "停止：$m"; exit $code }

# ---- 1. 帳密：release.env，沒有寫的才用環境變數 ----
$names = @('R2_ENDPOINT', 'R2_BUCKET', 'R2_ACCESS_KEY_ID', 'R2_SECRET_ACCESS_KEY')
$envFile = Join-Path $PSScriptRoot 'release.env'
$conf = @{}
if (Test-Path $envFile -PathType Leaf) {
  foreach ($line in [IO.File]::ReadAllLines($envFile, (New-Object Text.UTF8Encoding $false))) {
    $t = $line.Trim()
    if (-not $t -or $t.StartsWith('#')) { continue }
    $i = $t.IndexOf('=')
    if ($i -lt 1) { continue }
    $k = $t.Substring(0, $i).Trim().TrimStart([char]0xFEFF)
    $v = $t.Substring($i + 1).Trim()
    if ($names -contains $k -and $v) { $conf[$k] = $v }
  }
}
foreach ($n in $names) { if (-not $conf[$n]) { $e = [Environment]::GetEnvironmentVariable($n); if ($e) { $conf[$n] = $e } } }
$missing = $names | Where-Object { -not $conf[$_] }
if ($missing) { Fail ("缺：" + ($missing -join '、') + "。寫在 $envFile（照 release.env.example），不要放在指令列。") }
$endpoint = $conf['R2_ENDPOINT'].TrimEnd('/')
$bucket = $conf['R2_BUCKET']
if ($endpoint -notmatch '^https://' -and $endpoint -notmatch '^http://(127\.0\.0\.1|localhost)(:\d+)?$') {
  Fail "R2_ENDPOINT 要是 https:// 開頭（只有本機測試可以用 http://127.0.0.1）"
}
if ($bucket -notmatch '^[a-z0-9][a-z0-9-]{1,61}[a-z0-9]$') { Fail "R2_BUCKET 不是有效的貯體名稱" }

# ---- 2. 安裝檔 ----
if (-not $Exe) {
  $outDir = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..\..\..\CompanyofOne\app\target\installer\out'))
  $found = @(Get-ChildItem $outDir -Filter 'Trunifact-*.exe' -ErrorAction SilentlyContinue | Sort-Object LastWriteTime -Descending)
  if ($found.Count -eq 0) { Fail "$outDir 裡沒有 Trunifact-*.exe。先在 CompanyofOne 跑 tools\installer\build.ps1，或用 -Exe 指定安裝檔。" }
  $Exe = $found[0].FullName
}
if (-not (Test-Path $Exe -PathType Leaf)) { Fail "找不到安裝檔：$Exe" }
$file = Get-Item $Exe
$name = $file.Name
if ($name -notmatch '^Trunifact-\d+(\.\d+){1,3}\.exe$') { Fail "檔名「$name」不是 Trunifact-<版本>.exe（檔名要帶版本）" }
$size = $file.Length
$sha = (Get-FileHash $file.FullName -Algorithm SHA256).Hash.ToLower()
$url = "$endpoint/$bucket/$name"
$public = "$($PublicBase.TrimEnd('/'))/$name"
Write-Output "安裝檔：$($file.FullName)"
Write-Output ("  大小 {0} bytes，SHA-256 {1}" -f $size, $sha)
Write-Output "  上傳到：貯體 $bucket，物件 $name"
if ($DryRun) { Write-Output "（-DryRun：檢查通過，沒有連網路）"; Write-Output "公開網址會是：$public"; exit 0 }

# ---- 3. curl（Windows 內建；--aws-sigv4 要 7.75 以上） ----
$curl = Join-Path $env:SystemRoot 'System32\curl.exe'
if (-not (Test-Path $curl)) { $c = Get-Command curl.exe -ErrorAction SilentlyContinue; if ($c) { $curl = $c.Source } else { Fail '找不到 curl.exe' } }
# 帳密從標準輸入交給 curl（-K -），不出現在指令列和畫面
function Esc([string]$s) { $s.Replace('\', '\\').Replace('"', '\"') }
$cfg = 'user = "' + (Esc $conf['R2_ACCESS_KEY_ID']) + ':' + (Esc $conf['R2_SECRET_ACCESS_KEY']) + '"' + "`n"
# 自己開 curl 的程序，把設定以 UTF-8（不帶 BOM）寫進標準輸入。
# 不用 PowerShell 的管線：它可能在前面加 BOM，curl 就讀不懂設定檔的第一行（2026-12-09 實測）。
function Quote([string]$a) { if ($a -match '[\s"]') { '"' + $a.Replace('"', '\"') + '"' } else { $a } }
function S3([string[]]$curlArgs) {
  $all = @('-s', '-S', '--connect-timeout', '15', '--aws-sigv4', 'aws:amz:auto:s3', '-K', '-') + $curlArgs
  $psi = New-Object Diagnostics.ProcessStartInfo $curl
  $psi.Arguments = ($all | ForEach-Object { Quote $_ }) -join ' '
  $psi.UseShellExecute = $false; $psi.RedirectStandardInput = $true; $psi.RedirectStandardOutput = $true
  # .NET 用 Console.InputEncoding 建 curl 的標準輸入；它是帶 BOM 的 UTF-8 時，一開始就寫出 BOM。啟動前先換成不帶 BOM 的。
  $saved = [Console]::InputEncoding
  try { [Console]::InputEncoding = New-Object Text.UTF8Encoding $false } catch { }
  try { $proc = [Diagnostics.Process]::Start($psi) } finally { try { [Console]::InputEncoding = $saved } catch { } }
  $bytes = (New-Object Text.UTF8Encoding $false).GetBytes($cfg)
  $proc.StandardInput.BaseStream.Write($bytes, 0, $bytes.Length); $proc.StandardInput.Close()
  $out = $proc.StandardOutput.ReadToEnd(); $proc.WaitForExit()
  return @{ Code = $proc.ExitCode; Out = $out.Trim() }
}

# ---- 4. 同名的物件已經存在就拒絕 ----
$h = S3 @('-I', '-o', 'NUL', '-w', '%{http_code}', $url)
if ($h.Code -ne 0) { Fail "連不到 R2（curl 結束碼 $($h.Code)）" }
switch ($h.Out) {
  '200' { Fail "貯體裡已經有 $name。不覆蓋已發行的版本：在 CompanyofOne 改 app\pom.xml 的版本、重做安裝檔再發版。" 2 }
  '404' { }
  default { Fail "檢查同名物件時 R2 回 $($h.Out)（帳密或權限不對？）" }
}

# ---- 5. 上傳 ----
$t0 = Get-Date
$p = S3 @('-T', $file.FullName, '-H', 'Content-Type: application/octet-stream', '-o', 'NUL', '-w', '%{http_code}', $url)
if ($p.Code -ne 0 -or $p.Out -ne '200') { Fail "上傳失敗（curl 結束碼 $($p.Code)，HTTP $($p.Out)）" }
$secs = [math]::Round(((Get-Date) - $t0).TotalSeconds, 1)

# ---- 6. 上傳後確認大小 ----
$v = S3 @('-I', '-o', 'NUL', '-w', '%{http_code} %header{content-length}', $url)
$parts = "$($v.Out)".Split(' ')
if ($v.Code -ne 0 -or $parts[0] -ne '200' -or $parts[1] -ne "$size") { Fail "上傳後檢查不符（HTTP $($parts[0])，大小 $($parts[1])，本機 $size）" }

Write-Output "上傳完成：$secs 秒，R2 上的大小和本機相同。"
Write-Output "公開網址：$public"
Write-Output "接著（license-server\OPERATIONS.md 第 6 節「發版和通知買家」）：在 VPS 的 deploy\.env 把 RELEASE_URL 改成上面的網址，docker compose up -d；用瀏覽器打開網址確認下載；寄信通知買家。"
exit 0
