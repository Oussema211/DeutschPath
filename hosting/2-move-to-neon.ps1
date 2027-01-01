. (Join-Path $PSScriptRoot 'common.ps1')
Write-Host 'STEP 2: copy the saved database into Neon and prepare the settings for Render.'
Write-Host ''
$pgRestore = Find-PgTool 'pg_restore'
$psql = Find-PgTool 'psql'
$dump = Get-ChildItem $BackupDir -Filter 'render-*.dump' -ErrorAction SilentlyContinue | Sort-Object Name | Select-Object -Last 1
if (-not $dump) {
  Write-Host 'No saved database was found. The app can start with an empty one: lessons are added automatically, old accounts are lost.'
  if ((Read-Host 'Type EMPTY to continue without old accounts, or press Enter to stop') -cne 'EMPTY') { Stop-Here 'Run 1-save-database.bat first.' }
}
$url = Read-DatabaseUrl 'Paste the connection string from Neon, then press Enter'
if ($url -match 'render\.com') { Stop-Here 'This is the Render address. Paste the one from Neon.' }
# The app needs Neon's direct address; the "pooler" one does not support everything it uses.
$url = $url -replace '-pooler\.', '.'

$tables = & $psql --dbname $url -At -c "select count(*) from information_schema.tables where table_schema = 'public'"
if ($LASTEXITCODE -ne 0) { Stop-Here 'Could not connect to Neon. Copy the connection string again and retry.' }
if ([int]$tables -gt 0) {
  Write-Host "Neon already contains $tables tables, so nothing is copied again." -ForegroundColor Yellow
} elseif ($dump) {
  Write-Host "Copying $($dump.Name) ..."
  & $pgRestore --no-owner --no-acl --single-transaction --exit-on-error --dbname $url $dump.FullName
  if ($LASTEXITCODE -ne 0) { Stop-Here 'The copy failed and nothing was written to Neon. Read the message above.' }
  $users = & $psql --dbname $url -At -c 'select count(*) from users'
  Write-Host "Copied. Accounts now in Neon: $users" -ForegroundColor Green
}

# ---------- settings for Render ----------
$local = @{}
$envFile = Join-Path $Project '.env'
if (Test-Path $envFile) {
  foreach ($line in Get-Content $envFile -Encoding UTF8) {
    if ($line -match '^\s*([A-Z0-9_]+)\s*=(.*)$') { $local[$Matches[1]] = $Matches[2].Trim().Trim('"') }
  }
}
$null = $url -match '^postgres(?:ql)?://([^:]+):([^@]+)@([^/]+)/([^?]+)'
$user = [Uri]::UnescapeDataString($Matches[1]); $pass = [Uri]::UnescapeDataString($Matches[2])
$dbHost = $Matches[3]; $dbName = $Matches[4]
$bytes = New-Object byte[] 48
$rng = [Security.Cryptography.RandomNumberGenerator]::Create(); $rng.GetBytes($bytes); $rng.Dispose()

$s = New-Object Collections.Specialized.OrderedDictionary
$s['SPRING_PROFILES_ACTIVE'] = 'prod'
$s['DB_URL'] = "jdbc:postgresql://$dbHost/${dbName}?sslmode=require"
$s['DB_USER'] = $user
$s['DB_PASSWORD'] = $pass
$s['DB_POOL_SIZE'] = '5'
# Close unused connections, so Neon can sleep and its free hours last the whole month.
$s['SPRING_DATASOURCE_HIKARI_MINIMUM_IDLE'] = '0'
$s['SPRING_DATASOURCE_HIKARI_IDLE_TIMEOUT'] = '60000'
$s['JWT_SECRET'] = [Convert]::ToBase64String($bytes)
$s['REFRESH_COOKIE_SECURE'] = 'true'
$s['FORWARD_HEADERS_STRATEGY'] = 'native'
$s['JAVA_TOOL_OPTIONS'] = '-XX:+UseSerialGC -Xss512k -XX:MaxMetaspaceSize=192m'
$s['CORS_ALLOWED_ORIGINS'] = 'https://change-me.workers.dev'
$s['FRONTEND_URL'] = 'https://change-me.workers.dev'
$s['GEMINI_FREE_TIER'] = 'true'
foreach ($key in 'GEMINI_API_KEY', 'GOOGLE_CLIENT_ID', 'PAYMENT_FLOUCI_ACCOUNT', 'PAYMENT_FLOUCI_HOLDER', 'PAYMENT_D17_ACCOUNT',
    'PAYMENT_D17_HOLDER', 'SUPPORT_EMAIL', 'SUPPORT_PHONE', 'BOOTSTRAP_ADMIN_EMAIL', 'BOOTSTRAP_ADMIN_PASSWORD', 'MAIL_FROM',
    'MAIL_FROM_NAME', 'SMTP_HOST', 'SMTP_PORT', 'SMTP_USERNAME', 'SMTP_PASSWORD', 'SMTP_SECURITY') {
  if ($local[$key]) { $s[$key] = $local[$key] }
}
$lines = foreach ($key in $s.Keys) {
  $value = $s[$key]
  if ($value -match '[\s#''"]') { $value = '"' + $value.Replace('"', '\"') + '"' }
  "$key=$value"
}
New-Item -ItemType Directory -Force $BackupDir | Out-Null
$out = Join-Path $BackupDir 'render-settings.txt'
[IO.File]::WriteAllLines($out, [string[]]$lines)
Write-Host ''
Write-Host "DONE. Settings for Render: $out" -ForegroundColor Green
Write-Host 'That file contains passwords. Do not send it to anyone.'
if (-not $local['GEMINI_API_KEY']) { Write-Host 'GEMINI_API_KEY was not in .env: add it in Render yourself.' -ForegroundColor Yellow }
if ($env:OS -eq 'Windows_NT') { Start-Process notepad.exe $out }
