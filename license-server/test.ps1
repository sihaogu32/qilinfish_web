# 自測：在乾淨的資料夾啟動伺服器 → 自測 → 停止 → 重啟（驗證碼有效期 2 秒）→ 重啟後的自測 → 停止
# → 重啟（驗證碼限速：間隔 2 秒、一小時 5 次）→ 限速的自測 → 停止。
# 再跑寄信的自測（SelfTest.java --mail：假的 Cloudflare Email Sending API，不真的寄信）和
# Paddle 模式的自測（SelfTest.java --paddle：假的 Paddle API、本機簽章的通知，不連網路）和
# 資安修補 S1–S6 的邊界自測（SelfTest.java --limits：假付款模式、測試用的小上限）。這三段自己啟動和停止伺服器。
# 不碰正式的 data\ 資料夾裡的金鑰對和訂閱；用 data\selftest\、data\selftest-mail\、data\selftest-paddle\、data\selftest-limits\（每次先清空）。
# 用法：powershell -File test.ps1 [-Port 18081]（另外用 Port+1 收通知、Port+2 管理埠、Port+3 假的 Paddle API、Port+4 假的寄信 API）
param([int]$Port = 18081)
$ErrorActionPreference = 'Stop'
# 自測的輸出用 UTF-8（中文的 PASS／FAIL 行才看得懂）
[Console]::OutputEncoding = [Text.Encoding]::UTF8
$utf8 = '-Dstdout.encoding=UTF-8'
$here = $PSScriptRoot
$data = Join-Path $here 'data\selftest'
$mdata = Join-Path $here 'data\selftest-mail'
$pdata = Join-Path $here 'data\selftest-paddle'
$ldata = Join-Path $here 'data\selftest-limits'
$java = if ($env:JAVA_HOME -and (Test-Path (Join-Path $env:JAVA_HOME 'bin\java.exe'))) { Join-Path $env:JAVA_HOME 'bin\java.exe' }
        elseif (Test-Path (Join-Path $env:USERPROFILE '.jdks\temurin-21\bin\java.exe')) { Join-Path $env:USERPROFILE '.jdks\temurin-21\bin\java.exe' } else { 'java' }
if (Test-Path (Join-Path $data 'server.pid')) { & (Join-Path $here 'stop.ps1') -Data $data | Out-Null }
foreach ($d in @($data, $mdata, $pdata, $ldata)) { if (Test-Path $d) { Remove-Item -Recurse -Force $d } }
$fail = 0
try {
  Write-Output '== 第一次啟動（限速放寬：間隔 0 秒、一小時 1000 次）'
  & (Join-Path $here 'start.ps1') -Port $Port -Data $data -OtpMinGapSeconds 0 -OtpMaxPerHour 1000 -Java $java
  if ($LASTEXITCODE -ne 0) { throw '伺服器沒有啟動' }
  & $java $utf8 (Join-Path $here 'SelfTest.java') --base "http://127.0.0.1:$Port" --data $data
  if ($LASTEXITCODE -ne 0) { $fail++ }
  & (Join-Path $here 'stop.ps1') -Data $data
  Write-Output '== 重啟（驗證碼有效期 2 秒）'
  & (Join-Path $here 'start.ps1') -Port $Port -Data $data -OtpSeconds 2 -OtpMinGapSeconds 0 -OtpMaxPerHour 1000 -SiteUrl 'https://site.example.test' -Java $java
  if ($LASTEXITCODE -ne 0) { throw '伺服器沒有重新啟動' }
  & $java $utf8 (Join-Path $here 'SelfTest.java') --base "http://127.0.0.1:$Port" --data $data --after-restart
  if ($LASTEXITCODE -ne 0) { $fail++ }
  & (Join-Path $here 'stop.ps1') -Data $data
  Write-Output '== 重啟（驗證碼限速：間隔 2 秒、一小時 5 次）'
  & (Join-Path $here 'start.ps1') -Port $Port -Data $data -OtpMinGapSeconds 2 -OtpMaxPerHour 5 -Java $java
  if ($LASTEXITCODE -ne 0) { throw '伺服器沒有重新啟動' }
  & $java $utf8 (Join-Path $here 'SelfTest.java') --base "http://127.0.0.1:$Port" --data $data --throttle 2
  if ($LASTEXITCODE -ne 0) { $fail++ }
} finally {
  & (Join-Path $here 'stop.ps1') -Data $data
}
Write-Output '== 寄信（假的 Cloudflare Email Sending API）'
& $java $utf8 (Join-Path $here 'SelfTest.java') --mail --port $Port --data $mdata
if ($LASTEXITCODE -ne 0) { $fail++ }
Write-Output '== Paddle 模式（假的 Paddle API、本機簽章的通知）'
& $java $utf8 (Join-Path $here 'SelfTest.java') --paddle --port $Port --data $pdata
if ($LASTEXITCODE -ne 0) { $fail++ }
Write-Output '== 資安修補 S1–S6 的邊界（假付款模式、測試用的小上限）'
& $java $utf8 (Join-Path $here 'SelfTest.java') --limits --port $Port --data $ldata
if ($LASTEXITCODE -ne 0) { $fail++ }
if ($fail -eq 0) { Write-Output 'SELFTEST 全部通過'; exit 0 } else { Write-Output "SELFTEST 有 $fail 段失敗"; exit 1 }
