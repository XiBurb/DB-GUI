param([switch]$Report, [switch]$DbOnly)
$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot
$app = Join-Path $PSScriptRoot 'release\windows\SchoolJournal\SchoolJournal.exe'
if (!(Test-Path $app)) { throw 'Extract the complete Windows x64 package first.' }
if (!(Get-Command docker -ErrorAction SilentlyContinue)) { throw 'Start Docker Desktop to use the demonstration database.' }
$previousPort = $env:JOURNAL_PG_PORT
$previousSecretFile = $env:JOURNAL_BOOTSTRAP_FILE
$previousConfig = $env:JOURNAL_CONFIG
try {
    $composeArgs = @('compose')
    $psqlArgs = @('-q','-X','-v','ON_ERROR_STOP=1','-U','journal_setup','-d','school_journal')
    $state = '.local'
    if ($Report) {
        $project = 'school-journal-report-' + [guid]::NewGuid().ToString('N').Substring(0,12)
        $state = ".local/$project"
        $composeArgs += @('-p',$project)
        $env:JOURNAL_PG_PORT = '0'
        $psqlArgs += @('-v','report=1')
        Write-Host "Isolated demo: $project"
        Write-Host "After taking screenshots, remove this demo with: docker compose -p $project down --volumes"
    }
    New-Item -ItemType Directory -Force $state | Out-Null
    $env:JOURNAL_BOOTSTRAP_FILE = "$state/db-admin.txt"
    $secret = Join-Path $PSScriptRoot $env:JOURNAL_BOOTSTRAP_FILE
    if (!(Test-Path $secret)) {
        $bytes = New-Object byte[] 32
        $rng = [Security.Cryptography.RandomNumberGenerator]::Create()
        try { $rng.GetBytes($bytes) } finally { $rng.Dispose() }
        [IO.File]::WriteAllText($secret, [Convert]::ToBase64String($bytes))
    }
    docker @composeArgs up -d --wait --wait-timeout 180
    if ($LASTEXITCODE) { throw 'The demonstration database could not start.' }
    Write-Host 'Copy the initial passwords now. On subsequent starts the existing passwords are kept.'
    docker @composeArgs exec -T postgres psql @psqlArgs -f /journal-db/demo-passwords.sql
    if ($LASTEXITCODE) { throw 'Could not initialize demo accounts.' }
    if ($Report) {
        $address = docker @composeArgs port postgres 5432
        if ($LASTEXITCODE -or $address -notmatch '^127\.0\.0\.1:(\d+)$') { throw 'Could not determine the demo port.' }
        $port = $Matches[1]
        $env:JOURNAL_CONFIG = Join-Path (Resolve-Path $state).Path 'journal.properties'
        @('host=127.0.0.1',"port=$port",'database=school_journal','sslmode=prefer') | Set-Content -Encoding ASCII $env:JOURNAL_CONFIG
        docker @composeArgs cp postgres:/tmp/journal-first-start.txt "$state/first-start.txt"
        if ($LASTEXITCODE) { throw 'Could not copy the masked first-start receipt.' }
        Write-Host "PostgreSQL connection: $address"
        Write-Host "For a screenshot, open $state/first-start.txt in VS Code."
        Write-Host "Container status: docker compose -p $project ps"
        Write-Host "Sign in as the teacher: docker compose -p $project exec postgres psql -h 127.0.0.1 -U lr5_teacher_user -d school_journal -W"
    }
    if (!$DbOnly) { Start-Process $app }
} finally {
    $env:JOURNAL_PG_PORT = $previousPort
    $env:JOURNAL_BOOTSTRAP_FILE = $previousSecretFile
    $env:JOURNAL_CONFIG = $previousConfig
}
