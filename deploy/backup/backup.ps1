# Backup script for a WINDOWS desktop (needs the built-in OpenSSH client and openssl,
# e.g. the one shipped with Git for Windows). The dump is encrypted with AES-256.
# Usage: powershell -ExecutionPolicy Bypass -File backup.ps1 -Remote user@server -PassphraseFile C:\keys\backup.pass [-WithRecordings]
param(
  [Parameter(Mandatory = $true)][string]$Remote,
  [Parameter(Mandatory = $true)][string]$PassphraseFile,
  [string]$RemoteDir = "/opt/khajenasir",
  [string]$BackupDir = "$env:USERPROFILE\khajenasir-backups",
  [int]$Keep = 14,
  [switch]$WithRecordings
)
$ErrorActionPreference = "Stop"
if (-not (Test-Path $PassphraseFile) -or (Get-Item $PassphraseFile).Length -eq 0) { throw "passphrase file is missing or empty: $PassphraseFile" }
if (-not (Get-Command openssl -ErrorAction SilentlyContinue)) { throw "openssl was not found in PATH (install Git for Windows or OpenSSL)" }
New-Item -ItemType Directory -Force -Path "$BackupDir\db" | Out-Null
$log = "$BackupDir\backup.log"
function Log($m) { $line = "$(Get-Date -Format 'yyyy-MM-dd HH:mm:ss') $m"; Write-Host $line; Add-Content $log $line }
$stamp = Get-Date -Format "yyyyMMdd-HHmmss"
$out = "$BackupDir\db\mongo-$stamp.archive.gz.enc"
$enc = "openssl enc -aes-256-cbc -pbkdf2 -iter 600000 -salt -pass file:""$PassphraseFile"""
Log "start db dump from $Remote"
# cmd.exe redirection keeps the binary stream intact (PowerShell's '>' would corrupt it)
cmd /c "ssh $Remote ""cd $RemoteDir && docker compose exec -T mongo sh -c 'mongodump --db=khajenasir --archive --gzip -u \""`$MONGO_INITDB_ROOT_USERNAME\"" -p \""`$MONGO_INITDB_ROOT_PASSWORD\"" --authenticationDatabase admin'"" | $enc > ""$out"""
if ((Get-Item $out).Length -eq 0) { Log "dump is empty"; exit 1 }
Log "db dump ok (encrypted): $out"
cmd /c "ssh $Remote ""cd $RemoteDir && tar -czf - data/uploads"" | $enc > ""$BackupDir\db\uploads-$stamp.tar.gz.enc"""
Log "uploads archived (encrypted)"
if ($WithRecordings) {
  New-Item -ItemType Directory -Force -Path "$BackupDir\recordings" | Out-Null
  Log "recordings: use 'scp -r' or WSL rsync; recordings are large and deleted one week after each course"
}
Get-ChildItem "$BackupDir\db\mongo-*.archive.gz.enc" | Sort-Object LastWriteTime -Descending | Select-Object -Skip $Keep | Remove-Item -Force
Get-ChildItem "$BackupDir\db\uploads-*.tar.gz.enc" | Sort-Object LastWriteTime -Descending | Select-Object -Skip $Keep | Remove-Item -Force
Log "done"
