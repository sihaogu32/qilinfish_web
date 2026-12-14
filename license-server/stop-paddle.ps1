# 停掉 start-paddle.ps1 那一次啟動的程序（只停 <Data>\paddle.pid 記下的 PID，不用名稱停程序），再停用通知目的地。
# 用法：powershell -File stop-paddle.ps1 [-Data <資料夾>] [-KeepDestination] [-EnvFile <憑證檔>] [-Config <paddle-sandbox.conf>]
# -KeepDestination：不停用通知目的地（馬上要重啟時用）。
param(
  [string]$Data = (Join-Path $PSScriptRoot 'data'),
  [switch]$KeepDestination,
  [string]$EnvFile = (Join-Path $PSScriptRoot '..\.scratch\paddle-sandbox.env'),
  [string]$Config = (Join-Path $PSScriptRoot 'paddle-sandbox.conf')
)
$pidFile = Join-Path $Data 'paddle.pid'
if (Test-Path $pidFile) {
  foreach ($l in Get-Content $pidFile) {
    $name, $id = $l.Split(' ')
    if (Get-Process -Id ([int]$id) -ErrorAction SilentlyContinue) { Stop-Process -Id ([int]$id) -Force; Write-Output "已停止 $name pid=$id" }
    else { Write-Output "$name pid=$id 已經不在跑" }
  }
  Remove-Item $pidFile
  Remove-Item (Join-Path $Data 'server.pid') -ErrorAction SilentlyContinue
} else { Write-Output "沒有 $pidFile，沒有要停的程序。" }

if (-not $KeepDestination) {
  $cred = @{}
  foreach ($l in Get-Content -Encoding UTF8 $EnvFile) { if ($l -match '^\s*([A-Z_]+)\s*=\s*(.*?)\s*$') { $cred[$Matches[1]] = $Matches[2].Trim('"', "'") } }
  $ntf = $null
  foreach ($l in Get-Content -Encoding UTF8 $Config) { if ($l -match '^NTFSET_ID=(.*)$') { $ntf = $Matches[1].Trim() } }
  if ($ntf) {
    $H = @{ Authorization = "Bearer $($cred.PADDLE_API_KEY)"; 'Paddle-Version' = '1' }
    $r = Invoke-RestMethod -Method Patch -Uri "https://sandbox-api.paddle.com/notification-settings/$ntf" -Headers $H -ContentType 'application/json' -Body '{"active":false}'
    Write-Output "通知目的地 $ntf active=$($r.data.active)"
  }
}
