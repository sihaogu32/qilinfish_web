# 用 Paddle 模式（sandbox）啟動訂閱伺服器：開 Cloudflare quick tunnel → 把通知目的地換成這次的網址並啟用 → 啟動伺服器。
# 用法：powershell -File start-paddle.ps1 [-Port 18180] [-Data <資料夾>] [-TtlSeconds 86400] [-OtpSeconds 600]
#        [-EnvFile <憑證檔>] [-Config <paddle-sandbox.conf>] [-Cloudflared <cloudflared.exe>] [-Java <java.exe>]
#        [-ReleaseUrl <網址>] [-SiteUrl <網址>] [-PublicUrl <網址>]（有給才傳給伺服器的 --release-url、--site-url、--public-url）
# 通知的埠 = Port+1，只有這個埠經 tunnel 對外，而且只開 /webhooks/paddle 這一條路徑。
# PID 寫在 <Data>\paddle.pid（cloudflared 和 java 各一行）；stop-paddle.ps1 只停這兩個 PID。
# 密鑰：從憑證檔讀 PADDLE_API_KEY、PADDLE_CLIENT_TOKEN，通知的 secret 用 API 讀，都只放在這個腳本的變數裡；
# 只在啟動 java 的那一刻放進環境變數，java 啟動後就從這個腳本的環境移除。不寫檔、不印出。
param(
  [int]$Port = 18180,
  [string]$Data = (Join-Path $PSScriptRoot 'data'),
  [long]$TtlSeconds = 86400,
  [long]$OtpSeconds = 600,
  [string]$EnvFile = (Join-Path $PSScriptRoot '..\.scratch\paddle-sandbox.env'),
  [string]$Config = (Join-Path $PSScriptRoot 'paddle-sandbox.conf'),
  [string]$Cloudflared = 'cloudflared',
  [string]$Java = '',
  [string]$ReleaseUrl = '',
  [string]$SiteUrl = '',
  [string]$PublicUrl = ''
)
$ErrorActionPreference = 'Stop'
if (-not $Java) {
  if ($env:JAVA_HOME -and (Test-Path (Join-Path $env:JAVA_HOME 'bin\java.exe'))) { $Java = Join-Path $env:JAVA_HOME 'bin\java.exe' }
  elseif (Test-Path (Join-Path $env:USERPROFILE '.jdks\temurin-21\bin\java.exe')) { $Java = Join-Path $env:USERPROFILE '.jdks\temurin-21\bin\java.exe' }
  else { $Java = 'java' }
}
if (-not (Get-Command $Cloudflared -ErrorAction SilentlyContinue)) { Write-Output "找不到 cloudflared（$Cloudflared）。用 -Cloudflared 指定 cloudflared.exe 的路徑。"; exit 1 }
if (-not (Test-Path $EnvFile)) { Write-Output "找不到憑證檔：$EnvFile"; exit 1 }
$WebhookPort = $Port + 1
New-Item -ItemType Directory -Force $Data | Out-Null
$Data = (Resolve-Path $Data).Path
$Config = (Resolve-Path $Config).Path
$pidFile = Join-Path $Data 'paddle.pid'
if (Test-Path $pidFile) { Write-Output "已經有一次啟動的紀錄：$pidFile。先跑 stop-paddle.ps1 -Data `"$Data`"。"; exit 1 }
foreach ($p in @($Port, $WebhookPort)) {
  if (Get-NetTCPConnection -State Listen -LocalPort $p -ErrorAction SilentlyContinue) { Write-Output "埠 $p 已經被占用，沒有啟動。"; exit 1 }
}

$cred = @{}
foreach ($l in Get-Content -Encoding UTF8 $EnvFile) { if ($l -match '^\s*([A-Z_]+)\s*=\s*(.*?)\s*$') { $cred[$Matches[1]] = $Matches[2].Trim('"', "'") } }
if (-not $cred.PADDLE_API_KEY -or -not $cred.PADDLE_API_KEY.StartsWith('pdl_sdbx_')) { Write-Output '憑證檔沒有 sandbox 的 PADDLE_API_KEY。'; exit 1 }
if (-not $cred.PADDLE_CLIENT_TOKEN) { Write-Output '憑證檔沒有 PADDLE_CLIENT_TOKEN。'; exit 1 }
$conf = @{}
foreach ($l in Get-Content -Encoding UTF8 $Config) { if ($l -match '^([A-Z_]+)=(.*)$') { $conf[$Matches[1]] = $Matches[2].Trim() } }
if (-not $conf.NTFSET_ID -or -not $conf.PRICE_ID) { Write-Output "$Config 要有 PRICE_ID 和 NTFSET_ID。"; exit 1 }
$H = @{ Authorization = "Bearer $($cred.PADDLE_API_KEY)"; 'Paddle-Version' = '1' }
$API = 'https://sandbox-api.paddle.com'

# 1. tunnel（trycloudflare 偶爾限流回 429：最多試 6 次，間隔 10、20、30… 秒）
$cfLog = Join-Path $Data 'cloudflared.log'
$t0 = Get-Date
$pub = $null
for ($try = 1; $try -le 6 -and -not $pub; $try++) {
  $cfp = Start-Process -FilePath $Cloudflared -ArgumentList @('tunnel', '--no-autoupdate', '--url', "http://127.0.0.1:$WebhookPort") -RedirectStandardError $cfLog -RedirectStandardOutput "$cfLog.out" -WindowStyle Hidden -PassThru
  Set-Content $pidFile "cloudflared $($cfp.Id)"
  for ($i = 0; $i -lt 600 -and -not $pub; $i++) {
    Start-Sleep -Milliseconds 100
    $m = Select-String -Path $cfLog -Pattern 'https://[a-z0-9-]+\.trycloudflare\.com' -ErrorAction SilentlyContinue | Select-Object -First 1
    if ($m) { $pub = $m.Matches[0].Value; break }
    if ($cfp.HasExited) { break }
  }
  if (-not $pub) {
    $why = (Select-String -Path $cfLog -Pattern 'failed|error' -ErrorAction SilentlyContinue | Select-Object -Last 1).Line
    Write-Output "tunnel 第 $try 次沒有給網址：$why"
    if (-not $cfp.HasExited) { Stop-Process -Id $cfp.Id -Force -ErrorAction SilentlyContinue }
    Start-Sleep -Seconds (10 * $try)
  }
}
if (-not $pub) { Write-Output "tunnel 開不起來；看 $cfLog"; Remove-Item $pidFile -ErrorAction SilentlyContinue; exit 1 }
$hook = "$pub/webhooks/paddle"

# 2. 通知目的地：沿用設定檔的那一個，換成這次的網址並啟用；同時讀它的 secret（只放在變數裡）
$r = Invoke-RestMethod -Method Patch -Uri "$API/notification-settings/$($conf.NTFSET_ID)" -Headers $H -ContentType 'application/json' -Body (@{ destination = $hook; active = $true } | ConvertTo-Json)
Write-Output "已啟用通知目的地 $($r.data.id)"
$secret = $r.data.endpoint_secret_key
if (-not $secret) { $secret = (Invoke-RestMethod -Method Get -Uri "$API/notification-settings/$($conf.NTFSET_ID)" -Headers $H).data.endpoint_secret_key }
$r = $null
if (-not $secret) { Write-Output '讀不到通知目的地的 secret。請跑 stop-paddle.ps1 收掉 tunnel。'; exit 1 }

# 3. 伺服器
$src = Join-Path $PSScriptRoot 'LicenseServer.java'
$out = Join-Path $Data 'server.out'
# 伺服器的參數（沒有密鑰；密鑰只在環境變數）。-ReleaseUrl、-SiteUrl、-PublicUrl 有給才傳
$serverArgs = @("`"$src`"", '--mode', 'paddle', '--port', $Port, '--webhook-port', $WebhookPort, '--data', "`"$Data`"", '--paddle-config', "`"$Config`"", '--ttl-seconds', $TtlSeconds, '--otp-seconds', $OtpSeconds)
if ($ReleaseUrl) { $serverArgs += @('--release-url', $ReleaseUrl) }
if ($SiteUrl) { $serverArgs += @('--site-url', $SiteUrl) }
if ($PublicUrl) { $serverArgs += @('--public-url', $PublicUrl) }
$env:PADDLE_API_KEY = $cred.PADDLE_API_KEY; $env:PADDLE_CLIENT_TOKEN = $cred.PADDLE_CLIENT_TOKEN; $env:PADDLE_WEBHOOK_SECRET = $secret
try {
  $jp = Start-Process -FilePath $Java -ArgumentList $serverArgs `
    -RedirectStandardOutput $out -RedirectStandardError "$out.err" -WindowStyle Hidden -PassThru
} finally { Remove-Item Env:\PADDLE_API_KEY, Env:\PADDLE_CLIENT_TOKEN, Env:\PADDLE_WEBHOOK_SECRET -ErrorAction SilentlyContinue; $secret = $null }
Add-Content $pidFile "java $($jp.Id)"
Set-Content (Join-Path $Data 'server.pid') "$($jp.Id) $Port $($Port + 2)"
$ok = $false
for ($i = 0; $i -lt 300; $i++) {
  try { Invoke-WebRequest -UseBasicParsing "http://127.0.0.1:$($Port + 2)/admin/state" -TimeoutSec 2 | Out-Null; $ok = $true; break }
  catch { if ($jp.HasExited) { break }; Start-Sleep -Milliseconds 200 }
}
if (-not $ok) { Write-Output "伺服器沒有在埠 $Port 回應；看 $out.err。請跑 stop-paddle.ps1 -Data `"$Data`" 收掉 tunnel。"; exit 1 }

# 4. 等公開網址通（用 DoH 查網域，避免 Windows 把還沒生效的網域記成查無此網域）。通了會回 405（只收 POST）
$ready = $false
for ($i = 0; $i -lt 120; $i++) {
  $c = & curl.exe -s --doh-url https://1.1.1.1/dns-query -o NUL -w '%{http_code}' --max-time 5 $hook
  if ($c -eq '405') { $ready = $true; break }
  Start-Sleep -Milliseconds 500
}
$sec = [math]::Round(((Get-Date) - $t0).TotalSeconds, 1)
Set-Content (Join-Path $Data 'tunnel-url.txt') $pub
Write-Output "已啟動（Paddle 模式）：java pid=$($jp.Id) cloudflared pid=$($cfp.Id)"
Write-Output "伺服器參數：$(($serverArgs | Select-Object -Skip 1) -join ' ')"
Write-Output "訂閱頁：http://127.0.0.1:$Port/subscribe"
Write-Output "通知：$hook（公開網址$(if ($ready) { '已通' } else { '還沒通' })，從開 tunnel 起 $sec 秒）"
Write-Output "資料：$Data"
