# Shared helpers for the hosting scripts (Windows PowerShell 5.1 or newer).
$ErrorActionPreference = 'Stop'
$Project = Split-Path -Parent $PSScriptRoot
# Outside the project folder on purpose: it holds student data and passwords, so it must never reach GitHub.
$BackupDir = Join-Path (Split-Path -Parent $Project) 'deutschpath-backup'

function Stop-Here([string]$Message) {
  Write-Host ''
  Write-Host "STOPPED: $Message" -ForegroundColor Red
  exit 1
}

# Finds pg_dump, pg_restore or psql, version 17 or newer (Render's database is PostgreSQL 17).
function Find-PgTool([string]$Name) {
  $found = @()
  if ($env:ProgramFiles) {
    $root = Join-Path $env:ProgramFiles 'PostgreSQL'
    if (Test-Path $root) {
      foreach ($dir in Get-ChildItem $root -Directory) {
        $exe = Join-Path $dir.FullName "bin\$Name.exe"
        if (Test-Path $exe) { $found += $exe }
      }
    }
  }
  foreach ($cmd in @(Get-Command $Name -CommandType Application -ErrorAction SilentlyContinue)) { $found += $cmd.Source }
  foreach ($exe in $found) {
    if ((& $exe --version) -match '\s(\d+)[\.\s]' -and [int]$Matches[1] -ge 17) { return $exe }
  }
  Stop-Here "$Name 17 was not found. Install PostgreSQL 17 from https://www.postgresql.org/download/windows/ and run this again."
}

# Asks for a postgresql:// address and returns it cleaned, with encryption required.
function Read-DatabaseUrl([string]$Prompt) {
  $url = "$(Read-Host $Prompt)".Trim()
  $url = ($url -replace '^psql\s+', '').Trim().Trim("'", '"')
  if ($url -notmatch '^postgres(ql)?://[^:/@\s]+:[^@\s]+@[^/\s]+/[^?\s]+') {
    Stop-Here 'That is not a full database address. It must start with postgresql:// and contain the password.'
  }
  if ($url -match '\*{4,}') { Stop-Here 'The password is hidden (****). Click "Show password" first, then copy again.' }
  if ($url -notmatch 'sslmode=') { if ($url -match '\?') { $url += '&sslmode=require' } else { $url += '?sslmode=require' } }
  return $url
}
