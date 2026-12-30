param(
    [Parameter(Mandatory = $true)][string]$CurrentPackage,
    [Parameter(Mandatory = $false)][string]$PreviousPackage,
    [Parameter(Mandatory = $true)][string]$WorkDirectory,
    [Parameter(Mandatory = $true)][string]$TestClassesDirectory,
    [Parameter(Mandatory = $true)][string]$Version
)

$ErrorActionPreference = 'Stop'

$smokeHome = Join-Path $WorkDirectory 'home'
$isolated = Join-Path $WorkDirectory 'isolated'
$profileFintrax = Join-Path $env:USERPROFILE '.fintrax'
$profileDemo = Join-Path $env:USERPROFILE '.fintrax-demo'
$dataSentinel = Join-Path $profileFintrax 'data\installation-data-sentinel'
$backupSentinel = Join-Path $profileFintrax 'backups\installation-backup-sentinel'
$configurationSentinel = Join-Path $profileFintrax 'fintrax.properties'
$demoDataSentinel = Join-Path $profileDemo 'data\installation-data-sentinel'
$demoBackupSentinel = Join-Path $profileDemo 'backups\installation-backup-sentinel'
$demoConfigurationSentinel = Join-Path $profileDemo 'fintrax.properties'
$smokeConfigurationSentinel = Join-Path $smokeHome '.fintrax\fintrax.properties'
$smokeDataSentinel = Join-Path $smokeHome '.fintrax\data\demo-isolation-sentinel'
$smokeBackupSentinel = Join-Path $smokeHome '.fintrax\backups\demo-isolation-sentinel'

if ((Test-Path -LiteralPath $profileFintrax) -or (Test-Path -LiteralPath $profileDemo)) {
    throw "Refusing to modify existing profile data: $profileFintrax or $profileDemo"
}
if (Test-Path -LiteralPath $smokeHome) {
    throw "Refusing to modify existing isolated smoke home: $smokeHome"
}

try {
New-Item -ItemType Directory -Force -Path (Split-Path $dataSentinel), (Split-Path $backupSentinel), `
    (Split-Path $demoDataSentinel), (Split-Path $demoBackupSentinel), (Join-Path $smokeHome '.fintrax'), `
    (Split-Path $smokeDataSentinel), (Split-Path $smokeBackupSentinel), $isolated | Out-Null
Set-Content -NoNewline -Path $dataSentinel -Value 'existing data must survive package lifecycle'
Set-Content -NoNewline -Path $backupSentinel -Value 'existing backup must survive package lifecycle'
Set-Content -NoNewline -Path $configurationSentinel -Value 'smoke.sentinel=existing configuration must survive package lifecycle'
Set-Content -NoNewline -Path $demoDataSentinel -Value 'existing demo data must survive package lifecycle'
Set-Content -NoNewline -Path $demoBackupSentinel -Value 'existing demo backup must survive package lifecycle'
Set-Content -NoNewline -Path $demoConfigurationSentinel -Value 'smoke.sentinel=existing demo configuration must survive package lifecycle'
Set-Content -NoNewline -Path $smokeConfigurationSentinel `
    -Value 'smoke.sentinel=isolated demo launch and reset must preserve personal configuration'
Set-Content -NoNewline -Path $smokeDataSentinel -Value 'personal data sentinel'
Set-Content -NoNewline -Path $smokeBackupSentinel -Value 'personal backup sentinel'

function Assert-ExistingData {
    if ((Get-Content -Raw -Path $dataSentinel) -ne 'existing data must survive package lifecycle') {
        throw 'Existing user data changed during package lifecycle.'
    }
    if ((Get-Content -Raw -Path $backupSentinel) -ne 'existing backup must survive package lifecycle') {
        throw 'Existing user backup changed during package lifecycle.'
    }
    if ((Get-Content -Raw -Path $configurationSentinel) -ne 'smoke.sentinel=existing configuration must survive package lifecycle') {
        throw 'Existing user configuration changed during package lifecycle.'
    }
    if (@(Get-ChildItem -LiteralPath $profileFintrax -File -Recurse).Count -ne 3) {
        throw 'Package lifecycle changed files in the existing user profile.'
    }
    if ((Get-Content -Raw -Path $demoDataSentinel) -ne 'existing demo data must survive package lifecycle') {
        throw 'Existing demo data changed during package lifecycle.'
    }
    if ((Get-Content -Raw -Path $demoBackupSentinel) -ne 'existing demo backup must survive package lifecycle') {
        throw 'Existing demo backup changed during package lifecycle.'
    }
    if ((Get-Content -Raw -Path $demoConfigurationSentinel) -ne 'smoke.sentinel=existing demo configuration must survive package lifecycle') {
        throw 'Existing demo configuration changed during package lifecycle.'
    }
    if (@(Get-ChildItem -LiteralPath $profileDemo -File -Recurse).Count -ne 3) {
        throw 'Package lifecycle changed files in the existing demo profile.'
    }
}

function Assert-SmokePersonalData {
    if ((Get-Content -Raw -Path $smokeConfigurationSentinel) -ne
        'smoke.sentinel=isolated demo launch and reset must preserve personal configuration') {
        throw 'Demo launch or reset changed the isolated personal configuration.'
    }
    if ((Get-Content -Raw -Path $smokeDataSentinel) -ne 'personal data sentinel') {
        throw 'Demo launch or reset changed isolated personal data.'
    }
    if ((Get-Content -Raw -Path $smokeBackupSentinel) -ne 'personal backup sentinel') {
        throw 'Demo launch or reset changed isolated personal backups.'
    }
}

function Install-Package([string]$Path) {
    if (-not (Test-Path -LiteralPath $Path -PathType Leaf)) {
        throw "Fintrax installer package was not found: $Path"
    }
    Write-Output "Running installer: $Path"
    $install = Start-Process -FilePath $Path -ArgumentList @('-quiet', '-norestart') -Wait -PassThru
    if ($install.ExitCode -ne 0) {
        throw "Fintrax installer failed with exit code $($install.ExitCode)."
    }
}

function Get-FintraxUninstallEntry([string]$ExpectedVersion = '') {
    $registryPaths = @(
        'HKCU:\Software\Microsoft\Windows\CurrentVersion\Uninstall\*',
        'HKLM:\Software\Microsoft\Windows\CurrentVersion\Uninstall\*',
        'HKLM:\Software\WOW6432Node\Microsoft\Windows\CurrentVersion\Uninstall\*'
    )
    foreach ($registryPath in $registryPaths) {
        $entries = Get-ItemProperty -Path $registryPath -ErrorAction SilentlyContinue |
            Where-Object { $_.DisplayName -like 'Fintrax*' }
        if ($ExpectedVersion) {
            $versionPattern = '^' + [regex]::Escape($ExpectedVersion) + '(?:\.0)?$'
            $entry = $entries | Where-Object { ([string]$_.DisplayVersion) -match $versionPattern } |
                Select-Object -First 1
        } else {
            $entry = $entries | Select-Object -First 1
        }
        if ($null -ne $entry) {
            return $entry
        }
    }
    return $null
}

function Get-FintraxInstallation($entry) {
    $candidates = @()
    if ($entry.InstallLocation) {
        $candidates += (Join-Path $entry.InstallLocation 'Fintrax.exe')
    }
    $candidates += @(
        (Join-Path $env:LOCALAPPDATA 'Fintrax\Fintrax.exe'),
        (Join-Path $env:LOCALAPPDATA 'Programs\Fintrax\Fintrax.exe')
    )
    foreach ($candidate in $candidates) {
        if (-not (Test-Path -LiteralPath $candidate -PathType Leaf)) {
            continue
        }

        $installRoot = Split-Path $candidate
        $runtimeDirectory = Join-Path $installRoot 'runtime'
        $runtimeRelease = Join-Path $runtimeDirectory 'release'
        $runtimeLibrary = Join-Path $runtimeDirectory 'bin\server\jvm.dll'
        if ((Test-Path -LiteralPath $runtimeRelease -PathType Leaf) -and
            (Test-Path -LiteralPath $runtimeLibrary -PathType Leaf)) {
            return [pscustomobject]@{
                Launcher = $candidate
                ApplicationDirectory = (Join-Path $installRoot 'app')
                RuntimeDirectory = $runtimeDirectory
                RuntimeRelease = $runtimeRelease
            }
        }
        Write-Host "Ignoring launcher without bundled runtime: $candidate"
        Write-Host "Install root contents: $((Get-ChildItem -LiteralPath $installRoot -Force | Select-Object -ExpandProperty Name) -join ', ')"
    }
    throw 'Installed Fintrax launcher with bundled runtime was not found.'
}

function Uninstall-Fintrax($entry) {
    $uninstallString = [string]$entry.UninstallString
    $executable = if ($uninstallString.StartsWith('"')) {
        $uninstallString.Split('"')[1]
    } else {
        $uninstallString.Split(' ')[0]
    }
    $productCode = [regex]::Match($uninstallString, '\{[0-9A-Fa-f-]{36}\}').Value
    if ($executable -match '(?i)msiexec(\.exe)?$' -and $productCode) {
        $uninstall = Start-Process -FilePath $executable -ArgumentList @('/x', $productCode, '/qn', '/norestart') `
            -Wait -PassThru
    } else {
        $uninstall = Start-Process -FilePath $executable -ArgumentList @('-uninstall', '-quiet', '-norestart') `
            -Wait -PassThru
    }
    if ($uninstall.ExitCode -ne 0) {
        throw "Fintrax uninstaller failed with exit code $($uninstall.ExitCode)."
    }
}

function Start-FintraxSmoke($launcher) {
    $env:JAVA_TOOL_OPTIONS = "-Duser.home=$smokeHome"
    try {
        $arguments = @(
            "--fintrax.storage.path=$(Join-Path $isolated 'data')",
            "--fintrax.backup.path=$(Join-Path $isolated 'backups')",
            "--fintrax.config.path=$(Join-Path $isolated 'fintrax.properties')"
        )
        $process = Start-Process -FilePath $launcher -ArgumentList $arguments -PassThru `
            -RedirectStandardOutput (Join-Path $WorkDirectory 'launch.stdout.log') `
            -RedirectStandardError (Join-Path $WorkDirectory 'launch.stderr.log')
        Start-Sleep -Seconds 20
        $process.Refresh()
        if ($process.HasExited) {
            Get-Content (Join-Path $WorkDirectory 'launch.stdout.log')
            Get-Content (Join-Path $WorkDirectory 'launch.stderr.log')
            throw "Fintrax launcher exited during smoke launch with code $($process.ExitCode)."
        }
        & taskkill.exe /PID $process.Id /T /F | Out-Null
    } finally {
        Remove-Item Env:\JAVA_TOOL_OPTIONS -ErrorAction SilentlyContinue
    }
}

function Start-FintraxDemoSmoke($launcher) {
    $env:JAVA_TOOL_OPTIONS = "-Duser.home=$smokeHome"
    try {
        $process = Start-Process -FilePath $launcher -ArgumentList @('--demo') -PassThru `
            -RedirectStandardOutput (Join-Path $WorkDirectory 'demo-launch.stdout.log') `
            -RedirectStandardError (Join-Path $WorkDirectory 'demo-launch.stderr.log')
        Start-Sleep -Seconds 20
        $process.Refresh()
        if ($process.HasExited) {
            Get-Content (Join-Path $WorkDirectory 'demo-launch.stdout.log')
            Get-Content (Join-Path $WorkDirectory 'demo-launch.stderr.log')
            throw "Fintrax demo launcher exited during smoke launch with code $($process.ExitCode)."
        }
        & taskkill.exe /PID $process.Id /T /F | Out-Null
    } finally {
        Remove-Item Env:\JAVA_TOOL_OPTIONS -ErrorAction SilentlyContinue
    }
}

function Invoke-PackagedDemoResetSmoke($installation) {
    $java = Join-Path $env:JAVA_HOME 'bin\java.exe'
    $classPath = "$($installation.ApplicationDirectory)\*;$TestClassesDirectory"
    $environmentNames = @(
        'FINTRAX_CONFIG_PATH', 'FINTRAX_STORAGE_PATH', 'FINTRAX_BACKUP_PATH',
        'JAVA_TOOL_OPTIONS', 'JDK_JAVA_OPTIONS', '_JAVA_OPTIONS'
    )
    $savedEnvironment = @{}
    foreach ($name in $environmentNames) {
        $savedEnvironment[$name] = [Environment]::GetEnvironmentVariable($name, 'Process')
        Remove-Item -LiteralPath "Env:\$name" -ErrorAction SilentlyContinue
        if (Test-Path -LiteralPath "Env:\$name") {
            throw "Could not remove inherited process environment variable $name."
        }
    }
    try {
        & $java "-Duser.home=$smokeHome" '-cp' $classPath 'org.fintrax.app.PackagedDemoResetSmoke'
        if ($LASTEXITCODE -ne 0) {
            throw "Packaged demo reset smoke failed with exit code $LASTEXITCODE."
        }
    } finally {
        foreach ($name in $environmentNames) {
            if ($null -eq $savedEnvironment[$name]) {
                Remove-Item -LiteralPath "Env:\$name" -ErrorAction SilentlyContinue
            } else {
                Set-Item -LiteralPath "Env:\$name" -Value $savedEnvironment[$name]
            }
        }
    }
}

if ($PreviousPackage) {
    Install-Package $PreviousPackage
    if ($null -eq (Get-FintraxUninstallEntry '0.0.0')) {
        throw 'Previous Fintrax package did not register version 0.0.0.'
    }
    Assert-ExistingData
}

Install-Package $CurrentPackage
Assert-ExistingData
$entry = Get-FintraxUninstallEntry $Version
if ($null -eq $entry) {
    throw "Fintrax version $Version was not registered after installation."
}
if ($PreviousPackage -and $null -ne (Get-FintraxUninstallEntry '0.0.0')) {
    throw 'Fintrax upgrade left version 0.0.0 registered.'
}
$installation = Get-FintraxInstallation $entry
$launcher = $installation.Launcher
$runtimeDirectory = $installation.RuntimeDirectory
$runtimeMetadata = Get-Content -LiteralPath $installation.RuntimeRelease -Raw
if ($runtimeMetadata -notmatch 'JAVA_VERSION="21[."]') {
    throw "Expected bundled Java 21, got: $runtimeMetadata"
}
Write-Output "Using bundled Java runtime: $runtimeDirectory"
Start-FintraxSmoke $launcher
Assert-ExistingData
Assert-SmokePersonalData
Start-FintraxDemoSmoke $launcher
Assert-SmokePersonalData
if (-not (Test-Path -LiteralPath (Join-Path $smokeHome '.fintrax-demo\fintrax.properties'))) {
    throw 'Packaged demo launch did not create its isolated configuration.'
}
if (@(Get-ChildItem -LiteralPath (Join-Path $smokeHome '.fintrax-demo\data') -File -Recurse).Count -eq 0) {
    throw 'Packaged demo launch did not create isolated store data.'
}
Invoke-PackagedDemoResetSmoke $installation
Assert-SmokePersonalData

Uninstall-Fintrax $entry
Assert-ExistingData
Assert-SmokePersonalData
if ($null -ne (Get-FintraxUninstallEntry)) {
    throw 'Fintrax remained registered after uninstall.'
}
if (Test-Path -LiteralPath $launcher) {
    throw "Fintrax launcher remained after uninstall: $launcher"
}
if (Test-Path -LiteralPath $runtimeDirectory) {
    throw "Bundled Java runtime remained after uninstall: $runtimeDirectory"
}
Write-Output 'Windows x64 EXE install/upgrade/launch/uninstall smoke check passed'
} finally {
    Remove-Item -LiteralPath $dataSentinel, $backupSentinel, $configurationSentinel -Force -ErrorAction SilentlyContinue
    Remove-Item -LiteralPath (Join-Path $profileFintrax 'data'), (Join-Path $profileFintrax 'backups'), $profileFintrax `
        -Force -ErrorAction SilentlyContinue
    Remove-Item -LiteralPath $demoDataSentinel, $demoBackupSentinel, $demoConfigurationSentinel -Force -ErrorAction SilentlyContinue
    Remove-Item -LiteralPath (Join-Path $profileDemo 'data'), (Join-Path $profileDemo 'backups'), $profileDemo `
        -Force -ErrorAction SilentlyContinue
}
