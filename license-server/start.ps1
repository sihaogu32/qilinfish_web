# 啟動測試用的訂閱伺服器。只記錄自己啟動的 PID（存在資料夾的 server.pid）。
# 用法：powershell -File start.ps1 [-Port 18080] [-Data <資料夾>] [-TtlSeconds 86400] [-OtpSeconds 600]
#        [-OtpMinGapSeconds 60] [-OtpMaxPerHour 5] [-SiteUrl <官網>] [-PublicUrl <對外網址>] [-Java <java.exe>]
param(
  [int]$Port = 18080,
  [string]$Data = (Join-Path $PSScriptRoot 'data'),
  [long]$TtlSeconds = 86400,
  [long]$OtpSeconds = 600,
  [long]$OtpMinGapSeconds = 60,
  [int]$OtpMaxPerHour = 5,
  [string]$SiteUrl = '',
  [string]$PublicUrl = '',
  [string]$Java = ''
)
# 管理埠 = Port+2（伺服器的預設），只綁 127.0.0.1。等啟動時打管理埠的 /admin/state。
$AdminPort = $Port + 2
$ErrorActionPreference = 'Stop'
if (-not $Java) {
  if ($env:JAVA_HOME -and (Test-Path (Join-Path $env:JAVA_HOME 'bin\java.exe'))) { $Java = Join-Path $env:JAVA_HOME 'bin\java.exe' }
  elseif (Test-Path (Join-Path $env:USERPROFILE '.jdks\temurin-21\bin\java.exe')) { $Java = Join-Path $env:USERPROFILE '.jdks\temurin-21\bin\java.exe' }
  else { $Java = 'java' }
}
New-Item -ItemType Directory -Force $Data | Out-Null
$Data = (Resolve-Path $Data).Path
$pidFile = Join-Path $Data 'server.pid'
if (Test-Path $pidFile) {
  $old = [int]((Get-Content $pidFile -TotalCount 1).Split(' ')[0])
  if (Get-Process -Id $old -ErrorAction SilentlyContinue) { Write-Output "已經在跑：pid=$old（$pidFile）"; exit 0 }
  Remove-Item $pidFile
}
foreach ($pp in @($Port, $AdminPort)) {
  if (Get-NetTCPConnection -State Listen -LocalPort $pp -ErrorAction SilentlyContinue) { Write-Output "埠 $pp 已經被別的程式占用，沒有啟動。"; exit 1 }
}
$src = Join-Path $PSScriptRoot 'LicenseServer.java'
$out = Join-Path $Data 'server.out'
$argv = @("`"$src`"", '--port', $Port, '--data', "`"$Data`"", '--ttl-seconds', $TtlSeconds, '--otp-seconds', $OtpSeconds, '--otp-min-gap-seconds', $OtpMinGapSeconds, '--otp-max-per-hour', $OtpMaxPerHour)
if ($SiteUrl) { $argv += @('--site-url', $SiteUrl) }
if ($PublicUrl) { $argv += @('--public-url', $PublicUrl) }
$p = Start-Process -FilePath $Java -ArgumentList $argv -RedirectStandardOutput $out -RedirectStandardError "$out.err" -WindowStyle Hidden -PassThru
Set-Content $pidFile "$($p.Id) $Port $AdminPort"
for ($i = 0; $i -lt 150; $i++) {
  try {
    Invoke-WebRequest -UseBasicParsing "http://127.0.0.1:$Port/subscribe" -TimeoutSec 2 | Out-Null
    Invoke-WebRequest -UseBasicParsing "http://127.0.0.1:$AdminPort/admin/state" -TimeoutSec 2 | Out-Null
    Write-Output "已啟動：pid=$($p.Id) http://127.0.0.1:$Port/subscribe 管理埠=$AdminPort（只綁 127.0.0.1） 使用憑證有效期=${TtlSeconds}s 資料=$Data"
    exit 0
  } catch {
    if ($p.HasExited) { break }
    Start-Sleep -Milliseconds 200
  }
}
Write-Output "伺服器沒有在埠 $Port 回應；請看 $out.err"
if (-not $p.HasExited) { Stop-Process -Id $p.Id -Force }
Remove-Item $pidFile -ErrorAction SilentlyContinue
exit 1
