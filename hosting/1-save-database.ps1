. (Join-Path $PSScriptRoot 'common.ps1')
Write-Host 'STEP 1: save your Render database on this computer. This only reads; nothing on Render changes.'
Write-Host ''
$pgDump = Find-PgTool 'pg_dump'
$pgRestore = Find-PgTool 'pg_restore'
$psql = Find-PgTool 'psql'
$url = Read-DatabaseUrl 'Paste the External Database URL from Render, then press Enter'

New-Item -ItemType Directory -Force $BackupDir | Out-Null
$file = Join-Path $BackupDir ('render-' + (Get-Date -Format 'yyyyMMdd-HHmmss') + '.dump')
Write-Host 'Saving...'
& $pgDump --format=custom --no-owner --no-acl --file $file --dbname $url
if ($LASTEXITCODE -ne 0) {
  if (Test-Path $file) { Remove-Item $file }
  Stop-Here 'The database could not be saved. Read the message above. Usual causes: your IP address is not allowed yet in Render (Networking), or the database has already expired.'
}
$list = & $pgRestore --list $file
if ($LASTEXITCODE -ne 0 -or -not ($list -match 'TABLE DATA public users')) { Stop-Here "The file was created but the users table is not in it: $file" }
$users = & $psql --dbname $url -At -c 'select count(*) from users'
Write-Host ''
Write-Host "DONE. Saved to $file" -ForegroundColor Green
Write-Host "Accounts in the database: $users (this includes your admin account)"
