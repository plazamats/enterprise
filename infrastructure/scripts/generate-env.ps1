param([string]$AdminEmail = "")
$ErrorActionPreference = 'Stop'

$root = Split-Path -Parent (Split-Path -Parent $PSScriptRoot)
$example = Join-Path $root '.env.example'
$target = Join-Path $root '.env'

if (Test-Path $target) {
    Write-Host ".env already exists. Leaving it untouched."
    exit 0
}

function New-RandomBytes([int]$Count) {
    $bytes = New-Object byte[] $Count
    $rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
    $rng.GetBytes($bytes)
    $rng.Dispose()
    return ,$bytes
}

function New-Secret([int]$Count) {
    $text = [Convert]::ToBase64String((New-RandomBytes $Count))
    return ($text -replace '[=+/]', '')
}

$adminPassword = (New-Secret 18) + 'Aa1!'
$content = Get-Content -Path $example -Raw

function Set-Value([string]$Key, [string]$Value) {
    $script:content = [regex]::Replace($script:content, "(?m)^$Key=.*$", [System.Text.RegularExpressions.MatchEvaluator]{ param($m) "$Key=$Value" })
}

Set-Value 'POSTGRES_PASSWORD' (New-Secret 24)
Set-Value 'REDIS_PASSWORD' (New-Secret 24)
Set-Value 'JWT_SECRET' (New-Secret 48)
Set-Value 'MFA_ENCRYPTION_KEY' ([Convert]::ToBase64String((New-RandomBytes 32)))
Set-Value 'BOOTSTRAP_SUPERADMIN_PASSWORD' $adminPassword
if ($AdminEmail -ne "") {
    Set-Value 'BOOTSTRAP_SUPERADMIN_EMAIL' $AdminEmail
}

Set-Content -Path $target -Value $content -Encoding ascii
Write-Host "Created $target"
Write-Host "Platform administrator password (also stored in .env): $adminPassword"
if ($AdminEmail -eq "") {
    Write-Host "Set BOOTSTRAP_SUPERADMIN_EMAIL in .env before the first start."
}
