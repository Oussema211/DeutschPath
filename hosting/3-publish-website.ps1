. (Join-Path $PSScriptRoot 'common.ps1')
Write-Host 'STEP 3: build the website and publish it on Cloudflare. Run this again after every website change.'
Write-Host ''
$saved = Join-Path $BackupDir 'api-address.txt'
$old = ''
if (Test-Path $saved) { $old = (Get-Content $saved -TotalCount 1).Trim() }
$question = 'Paste the API address from Render (https://....onrender.com)'
if ($old) { $question += " or press Enter to keep $old" }
$api = "$(Read-Host $question)".Trim()
if (-not $api) { $api = $old }
if ($api -notmatch '^(https://[a-z0-9-]+\.onrender\.com)(/.*)?$') { Stop-Here 'The address must look like https://deutschpath-api-eu.onrender.com' }
$api = $Matches[1]

if (-not (Get-Command pnpm -ErrorAction SilentlyContinue)) { Stop-Here 'pnpm was not found. Install Node.js 22 or newer from https://nodejs.org, then run: corepack enable' }
Push-Location (Join-Path $Project 'frontend')
try {
  pnpm install --frozen-lockfile
  if ($LASTEXITCODE -ne 0) { Stop-Here 'Installing packages failed. Read the message above.' }
  pnpm build
  if ($LASTEXITCODE -ne 0) { Stop-Here 'The website did not build. Read the message above.' }
  $env:WRANGLER_HIDE_BANNER = 'true'
  Write-Host 'If a browser page opens, sign in to Cloudflare and click Allow.' -ForegroundColor Yellow
  pnpm dlx --allow-build=esbuild --allow-build=workerd wrangler@4 deploy --var "API_ORIGIN:$api"
  if ($LASTEXITCODE -ne 0) { Stop-Here 'Publishing failed. Read the message above, then run this again.' }
} finally { Pop-Location }
New-Item -ItemType Directory -Force $BackupDir | Out-Null
[IO.File]::WriteAllText($saved, $api)
Write-Host ''
Write-Host 'DONE. Your website address is the https://deutschpath....workers.dev line above.' -ForegroundColor Green
