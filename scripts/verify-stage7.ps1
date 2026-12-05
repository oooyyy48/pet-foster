#Requires -Version 7.0
[CmdletBinding()]
param(
    [string]$Revision = 'HEAD',
    [string]$NpmCache,
    [string[]]$BrowserFilter = @(),
    [switch]$SkipBackendRegression,
    [switch]$Offline
)

$ErrorActionPreference = 'Stop'
$root = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$scratch = Join-Path ([IO.Path]::GetTempPath()) ('pet-foster-stage7-' + [guid]::NewGuid().ToString('N'))
$checkout = Join-Path $scratch 'checkout'
$archive = Join-Path $scratch 'source.zip'
$data = Join-Path $scratch 'mysql'
$uploads = Join-Path $scratch 'uploads'
$dist = Join-Path $scratch 'dist'
New-Item -ItemType Directory -Path $scratch, $checkout, $uploads | Out-Null
Write-Host "Stage 7 evidence: $scratch"

function Invoke-Checked {
    param([string]$Program, [string[]]$Arguments)
    & $Program @Arguments
    if ($LASTEXITCODE -ne 0) { throw "$Program failed (exit $LASTEXITCODE)." }
}

function Get-LoopbackPort {
    $listener = [Net.Sockets.TcpListener]::new([Net.IPAddress]::Loopback, 0)
    $listener.Start()
    try { return $listener.LocalEndpoint.Port } finally { $listener.Stop() }
}

function Start-LocalProcess {
    param([string]$Program, [string[]]$Arguments, [string]$Directory, [string]$Name)
    Start-Process -PassThru -WindowStyle Hidden -FilePath $Program -ArgumentList $Arguments `
        -WorkingDirectory $Directory -RedirectStandardOutput (Join-Path $scratch "$Name.out.log") `
        -RedirectStandardError (Join-Path $scratch "$Name.err.log")
}

function Wait-Ready {
    param($Process, [scriptblock]$Probe, [string]$Name)
    for ($i = 0; $i -lt 120; $i++) {
        if ($Process.HasExited) { throw "$Name stopped before it was ready. See $scratch." }
        if (& $Probe) { return }
        Start-Sleep -Milliseconds 500
    }
    throw "Timed out waiting for $Name. See $scratch."
}

function Test-Http([string]$Uri) {
    try { return (Invoke-WebRequest -Uri $Uri -TimeoutSec 2 -SkipHttpErrorCheck).StatusCode -eq 200 }
    catch { return $false }
}

function Stop-LocalProcess($Process) {
    if ($null -ne $Process -and !$Process.HasExited) {
        $Process.Kill()
        $null = $Process.WaitForExit(8000)
    }
}

function Invoke-Json {
    param([string]$Base, [string]$Path, [string]$Method, [hashtable]$Payload, [string]$Token, [int]$Status = 200)
    $headers = @{}
    if ($Token) { $headers.Authorization = "Bearer $Token" }
    $request = @{ Uri = "$Base/api/v1$Path"; Method = $Method; Headers = $headers; SkipHttpErrorCheck = $true; TimeoutSec = 10 }
    if ($null -ne $Payload) {
        $request.ContentType = 'application/json'
        $request.Body = ConvertTo-Json -Compress -InputObject $Payload
    }
    $response = Invoke-WebRequest @request
    if ($response.StatusCode -ne $Status) { throw "$Method $Path returned $($response.StatusCode); expected $Status." }
    return ($response.Content | ConvertFrom-Json).data
}

$sqlProcess = $apiProcess = $uiProcess = $null
$dbVerified = $false
$envBefore = @{}
$envNames = @(
    'FOSTER_TEST_DB_URL','FOSTER_TEST_DB_USER','FOSTER_TEST_DB_PASSWORD','SPRING_PROFILES_ACTIVE',
    'SPRING_CONFIG_LOCATION','SPRING_CONFIG_ADDITIONAL_LOCATION','SPRING_APPLICATION_JSON','DB_URL','DB_USERNAME','DB_PASSWORD',
    'JWT_SECRET','UPLOAD_ROOT','DEMO_TOPUP_ENABLED','ORDER_TIMEOUT_JOB_ENABLED','NOTIFICATION_DELIVERY_ENABLED',
    'BOOTSTRAP_ADMIN_PHONE','BOOTSTRAP_ADMIN_PASSWORD','BOOTSTRAP_ADMIN_ASSISTANT_READ','BOOTSTRAP_SITE_OWNER',
    'DEEPSEEK_API_KEY','DEEPSEEK_BASE_URL','DEEPSEEK_MODEL','ASSISTANT_FAQ_MODE','PLATFORM_TIME_ZONE','MYSQL_PWD',
    'API_PROXY_TARGET','VITE_API_BASE_URL','VITE_MAP_TILE_URL','E2E_REAL_API','E2E_STAGE6_REAL_API','E2E_STAGE3_TIMEOUT',
    'E2E_STAGE5_DB_PORT','E2E_ADMIN_PHONE','E2E_ADMIN_PASSWORD','E2E_STAGE6_ADMIN_PHONE','E2E_STAGE6_ADMIN_PASSWORD',
    'E2E_STAGE6_READER_PHONE','E2E_STAGE6_READER_PASSWORD','STAGE7_BASE_URL','STAGE7_CUSTOMER_PHONE','STAGE7_CUSTOMER_PASSWORD',
    'PW_STAGE7_CHANNEL','JAVA_TOOL_OPTIONS','JDK_JAVA_OPTIONS','_JAVA_OPTIONS'
)
$envNames = @($envNames + @(Get-ChildItem Env: | Where-Object Name -Match '^(SPRING_|FOSTER_|DEEPSEEK_)' |
    Select-Object -ExpandProperty Name) | Select-Object -Unique)
foreach ($name in $envNames) { $envBefore[$name] = [Environment]::GetEnvironmentVariable($name, 'Process') }

Push-Location $root
try {
    Invoke-Checked git @('archive', '--format=zip', "--output=$archive", $Revision)
    Expand-Archive -LiteralPath $archive -DestinationPath $checkout

    $mysqlServer = (Get-Command mysqld.exe -ErrorAction Stop).Source
    $mysql = (Get-Command mysql.exe -ErrorAction Stop).Source
    $mysqlAdmin = (Get-Command mysqladmin.exe -ErrorAction Stop).Source
    $java = (Get-Command java.exe -ErrorAction Stop).Source
    $node = (Get-Command node.exe -ErrorAction Stop).Source
    $mvn = (Get-Command mvn.cmd -ErrorAction Stop).Source
    $backend = Join-Path $checkout 'backend'
    $frontend = Join-Path $checkout 'frontend'
    $dbPort = Get-LoopbackPort
    $apiPort = Get-LoopbackPort
    $uiPort = Get-LoopbackPort
    if (@($dbPort, $apiPort, $uiPort | Select-Object -Unique).Count -ne 3) { throw 'Port collision: rerun the check.' }

    # Never use the machine's MySQL defaults, service, data directory or credentials.
    $env:MYSQL_PWD = $null
    Invoke-Checked $mysqlServer @('--no-defaults', '--initialize-insecure', "--datadir=$data", "--log-error=$scratch/mysql-init.log")
    $sqlProcess = Start-LocalProcess $mysqlServer @('--no-defaults', "`"--datadir=$data`"", '--bind-address=127.0.0.1',
        "--port=$dbPort", '--mysqlx=OFF', '--default-time-zone=+00:00', "`"--log-error=$scratch/mysql.log`"") $scratch 'mysql-process'
    $dbArgs = @('--no-defaults', '--protocol=TCP', '--host=127.0.0.1', "--port=$dbPort", '--user=root')
    # Check both the port and data directory before issuing any mutating statements.
    Wait-Ready $sqlProcess {
        $observed = & $mysql @dbArgs '--batch' '--skip-column-names' '-e' 'SELECT @@datadir' 2>$null
        if ($LASTEXITCODE -ne 0 -or !$observed) { return $false }
        [IO.Path]::GetFullPath($observed.TrimEnd('\','/')) -eq [IO.Path]::GetFullPath($data)
    } 'Isolated MySQL'
    $dbVerified = $true
    Invoke-Checked $mysql ($dbArgs + @('-e', 'CREATE DATABASE pet_foster_tests CHARACTER SET utf8mb4; CREATE DATABASE pet_foster CHARACTER SET utf8mb4;'))
    foreach ($name in $envNames) { [Environment]::SetEnvironmentVariable($name, $null, 'Process') }

    Set-Location -LiteralPath $backend
    $env:FOSTER_TEST_DB_URL = "jdbc:mysql://127.0.0.1:$dbPort/pet_foster_tests"
    $env:FOSTER_TEST_DB_USER = 'root'
    $mavenArgs = @("-Dmaven.repo.local=$env:USERPROFILE/.m2/repository", '-Passistant-compat', 'clean', 'verify')
    if ($SkipBackendRegression) { $mavenArgs += '-DskipTests' }
    if ($Offline) { $mavenArgs = @('-o') + $mavenArgs }
    Invoke-Checked $mvn $mavenArgs
    $env:FOSTER_TEST_DB_URL = $null

    Set-Location -LiteralPath $frontend
    $npmArgs = @('ci', '--no-audit', '--no-fund')
    if ($NpmCache) { $npmArgs += @('--cache', $NpmCache) }
    if ($Offline) { $npmArgs += '--offline' }
    Invoke-Checked 'npm.cmd' $npmArgs
    Invoke-Checked 'npm.cmd' @('run', 'lint')
    Invoke-Checked 'npm.cmd' @('test')
    $env:VITE_API_BASE_URL = '/api/v1'
    # Real search tests replace this URL with a local fixture; it is not a deployment tile provider.
    $env:VITE_MAP_TILE_URL = 'https://tiles.test/{z}/{x}/{y}.png'
    Invoke-Checked 'npm.cmd' @('run', 'build', '--', '--outDir', $dist)

    $env:DB_URL = "jdbc:mysql://127.0.0.1:$dbPort/pet_foster"
    $env:DB_USERNAME = 'stage7_app'
    $env:DB_PASSWORD = 'Stage7-' + [guid]::NewGuid().ToString('N')
    # Supply a real password to the prod profile; root is only for the isolated test harness.
    "CREATE USER 'stage7_app'@'localhost' IDENTIFIED BY '$env:DB_PASSWORD'; GRANT ALL ON pet_foster.* TO 'stage7_app'@'localhost';" |
        & $mysql @dbArgs
    if ($LASTEXITCODE) { throw 'Could not provision the isolated application user.' }
    $env:UPLOAD_ROOT = $uploads
    $env:JWT_SECRET = [Convert]::ToBase64String([Security.Cryptography.RandomNumberGenerator]::GetBytes(32))
    $env:BOOTSTRAP_ADMIN_PHONE = '13999007001'
    $env:BOOTSTRAP_ADMIN_PASSWORD = 'Stage7-' + [guid]::NewGuid().ToString('N')
    $env:BOOTSTRAP_SITE_OWNER = 'true'
    $env:PLATFORM_TIME_ZONE = 'Asia/Shanghai'
    $env:DEMO_TOPUP_ENABLED = 'true'
    $env:ORDER_TIMEOUT_JOB_ENABLED = 'false'
    $env:NOTIFICATION_DELIVERY_ENABLED = 'true'
    $env:ASSISTANT_FAQ_MODE = 'RULE_ONLY'
    $api = "http://127.0.0.1:$apiPort"
    $ui = "http://127.0.0.1:$uiPort"
    $jar = (Get-ChildItem -LiteralPath (Join-Path $backend 'target') -Filter 'foster-*.jar' -File | Select-Object -First 1).FullName
    $javaArgs = @('-jar', "`"$jar`"", '--server.address=127.0.0.1', "--server.port=$apiPort")
    $apiProcess = Start-LocalProcess $java ($javaArgs + '--spring.profiles.active=local') $backend 'api-local'
    Wait-Ready $apiProcess { Test-Http "$api/api/v1/institutions" } 'Local API'

    $owner = @{ phone = $env:BOOTSTRAP_ADMIN_PHONE; password = $env:BOOTSTRAP_ADMIN_PASSWORD }
    $ownerToken = (Invoke-Json $api '/auth/login' 'POST' $owner).accessToken
    $publisher = @{ phone = '13999007002'; password = ('Stage7-' + [guid]::NewGuid().ToString('N')) }
    $publisherRequest = $publisher.Clone()
    $publisherRequest.reason = 'Isolated Stage 7 verification'
    $null = Invoke-Json $api '/admin/accounts/administrators' 'POST' $publisherRequest $ownerToken
    Invoke-Checked $mysql ($dbArgs + @('pet_foster', '-e', "INSERT INTO admin_permission (account_id, permission_code) SELECT id,'ASSISTANT_MESSAGE_READ' FROM account WHERE phone='$($owner.phone)' AND role='ADMIN';"))
    Invoke-Checked $mysql ($dbArgs + @('pet_foster', '-e', 'SELECT version, success FROM flyway_schema_history ORDER BY installed_rank;'))

    $env:API_PROXY_TARGET = $api
    $uiProcess = Start-LocalProcess $node @('node_modules/vite/bin/vite.js', 'preview', '--host', '127.0.0.1',
        '--port', $uiPort, '--strictPort', '--outDir', "`"$dist`"") $frontend 'ui'
    Wait-Ready $uiProcess { Test-Http "$ui/api/v1/institutions" } 'Built frontend and proxy'
    $env:E2E_REAL_API = '1'
    $env:E2E_STAGE6_REAL_API = '1'
    $env:E2E_STAGE5_DB_PORT = $dbPort
    $env:E2E_ADMIN_PHONE = $owner.phone
    $env:E2E_ADMIN_PASSWORD = $owner.password
    $env:E2E_STAGE6_ADMIN_PHONE = $publisher.phone
    $env:E2E_STAGE6_ADMIN_PASSWORD = $publisher.password
    $env:E2E_STAGE6_READER_PHONE = $owner.phone
    $env:E2E_STAGE6_READER_PASSWORD = $owner.password
    $pwConfig = Join-Path $frontend 'stage7.generated.config.cjs'
    $channel = if ($env:PW_CHANNEL) { $env:PW_CHANNEL } else { 'chrome' }
    $pw = @{ testDir = './tests/e2e'; use = @{ channel = $channel; baseURL = $ui; trace = 'off' } } | ConvertTo-Json -Compress
    Set-Content -LiteralPath $pwConfig -Value "module.exports = $pw;"
    Invoke-Checked $node (@('node_modules/@playwright/test/cli.js', 'test', '--config', $pwConfig,
        '--workers=1', '--output', (Join-Path $scratch 'playwright')) + $BrowserFilter)

    $customer = @{ phone = '13999007003'; password = ('Stage7-' + [guid]::NewGuid().ToString('N')); role = 'CUSTOMER' }
    $null = Invoke-Json $api '/auth/register' 'POST' $customer -Status 201
    Stop-LocalProcess $apiProcess
    $env:BOOTSTRAP_ADMIN_PHONE = $null
    $env:BOOTSTRAP_ADMIN_PASSWORD = $null
    $env:BOOTSTRAP_SITE_OWNER = $null
    $env:DEMO_TOPUP_ENABLED = $null
    $apiProcess = Start-LocalProcess $java ($javaArgs + '--spring.profiles.active=prod') $backend 'api-prod'
    Wait-Ready $apiProcess { Test-Http "$api/api/v1/institutions" } 'Production-profile API'
    $token = (Invoke-Json $api '/auth/login' 'POST' $customer).accessToken
    if ((Invoke-Json $api '/wallet' 'GET' $null $token).demoTopupEnabled) {
        throw 'Production profile exposes demo top-ups by default.'
    }
    $null = Invoke-Json $api '/wallet/demo-topups' 'POST' @{
        requestId = [guid]::NewGuid().ToString(); amount = '1.00'
    } $token 403
    Write-Host 'Production default: demo top-up disabled in wallet and HTTP 403 on write.'
    $env:STAGE7_BASE_URL = $ui
    $env:STAGE7_CUSTOMER_PHONE = $customer.phone
    $env:STAGE7_CUSTOMER_PASSWORD = $customer.password
    $env:PW_STAGE7_CHANNEL = $channel
    @'
import { chromium } from 'playwright'
const browser = await chromium.launch({ channel: process.env.PW_STAGE7_CHANNEL })
try {
  const page = await browser.newPage({ baseURL: process.env.STAGE7_BASE_URL, viewport: { width: 390, height: 844 } })
  await page.goto('/account/wallet?topup=1')
  await page.getByLabel('手机号').fill(process.env.STAGE7_CUSTOMER_PHONE)
  await page.getByLabel('密码', { exact: true }).fill(process.env.STAGE7_CUSTOMER_PASSWORD)
  await page.getByRole('button', { name: '登录', exact: true }).click()
  await page.waitForURL('**/account/wallet?topup=1')
  await page.getByRole('region', { name: '模拟钱包余额' }).waitFor()
  await page.reload()
  await page.getByRole('region', { name: '模拟钱包余额' }).waitFor()
  if (await page.getByRole('button', { name: /充值/ }).count()) throw new Error('Top-up button remains visible')
  if (await page.getByLabel('充值金额').count()) throw new Error('Top-up query opened the form')
  if (await page.evaluate(() => document.documentElement.scrollWidth > window.innerWidth)) throw new Error('Mobile wallet overflows')
  console.log('Production build: login deep link, refresh, mobile layout and hidden top-up verified.')
} finally { await browser.close() }
'@ | & $node --input-type=module
    if ($LASTEXITCODE) { throw 'Production build browser smoke failed.' }
    if ($SkipBackendRegression -or $BrowserFilter.Count) { Write-Host "Stage 7 targeted checks passed. Evidence: $scratch" }
    else { Write-Host "Stage 7 passed. Evidence: $scratch" }
} finally {
    Stop-LocalProcess $uiProcess
    Stop-LocalProcess $apiProcess
    if ($dbVerified -and $null -ne $sqlProcess -and !$sqlProcess.HasExited) {
        & $mysqlAdmin @dbArgs shutdown 2>$null | Out-Null
        $null = $sqlProcess.WaitForExit(8000)
    }
    Stop-LocalProcess $sqlProcess
    foreach ($name in $envBefore.Keys) { [Environment]::SetEnvironmentVariable($name, $envBefore[$name], 'Process') }
    Pop-Location
}
