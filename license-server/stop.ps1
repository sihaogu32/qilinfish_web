# 停止 start.ps1 啟動的那一個 PID（從資料夾的 server.pid 讀），然後確認主埠和管理埠已經空出來。不用名稱停程序。
# 用法：powershell -File stop.ps1 [-Data <資料夾>]
param([string]$Data = (Join-Path $PSScriptRoot 'data'))
$pidFile = Join-Path $Data 'server.pid'
if (-not (Test-Path $pidFile)) { Write-Output "沒有 server.pid（$Data），沒有要停的。"; exit 0 }
$parts = (Get-Content $pidFile -TotalCount 1).Split(' ')
$id = [int]$parts[0]
$ports = @()
if ($parts.Length -gt 1) { $ports += [int]$parts[1] }
if ($parts.Length -gt 2) { $ports += [int]$parts[2] }
if (Get-Process -Id $id -ErrorAction SilentlyContinue) { Stop-Process -Id $id -Force; Write-Output "已停止：pid=$id" }
else { Write-Output "pid=$id 已經不在跑。" }
Remove-Item $pidFile
foreach ($port in $ports) {
  $free = $false
  for ($i = 0; $i -lt 50; $i++) {
    if (-not (Get-NetTCPConnection -State Listen -LocalPort $port -ErrorAction SilentlyContinue)) { $free = $true; break }
    Start-Sleep -Milliseconds 200
  }
  if ($free) { Write-Output "埠 $port 已空出。" } else { Write-Output "埠 $port 還在使用中。"; exit 1 }
}
exit 0
