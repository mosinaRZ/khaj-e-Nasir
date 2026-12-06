# Backup script for a WINDOWS desktop (needs the built-in OpenSSH client).
# Usage: powershell -ExecutionPolicy Bypass -File backup.ps1 -Remote user@server [-WithRecordings]
param(
  [Parameter(Mandatory = $true)][string]$Remote,
  [string]$RemoteDir = "/opt/khajenasir",
  [string]$BackupDir = "$env:USERPROFILE\khajenasir-backups",
  [int]$Keep = 14,
  [switch]$WithRecordings
)
$ErrorActionPreference = "Stop"
New-Item -ItemType Directory -Force -Path "$BackupDir\db" | Out-Null
$log = "$BackupDir\backup.log"
function Log($m) { $line = "$(Get-Date -Format 'yyyy-MM-dd HH:mm:ss') $m"; Write-Host $line; Add-Content $log $line }
$stamp = Get-Date -Format "yyyyMMdd-HHmmss"
$out = "$BackupDir\db\mongo-$stamp.archive.gz"
Log "start db dump from $Remote"
# cmd.exe redirection keeps the binary stream intact (PowerShell's '>' would corrupt it)
cmd /c "ssh $Remote ""cd $RemoteDir && docker compose exec -T mongo mongodump --db=khajenasir --archive --gzip"" > ""$out"""
if ((Get-Item $out).Length -eq 0) { Log "dump is empty"; exit 1 }
Log "db dump ok: $out"
cmd /c "ssh $Remote ""cd $RemoteDir && tar -czf - data/uploads"" > ""$BackupDir\db\uploads-$stamp.tar.gz"""
Log "uploads archived"
if ($WithRecordings) {
  New-Item -ItemType Directory -Force -Path "$BackupDir\recordings" | Out-Null
  Log "recordings: use 'scp -r' or WSL rsync; recordings are large and deleted one week after each course"
}
Get-ChildItem "$BackupDir\db\mongo-*.archive.gz" | Sort-Object LastWriteTime -Descending | Select-Object -Skip $Keep | Remove-Item -Force
Log "done"
