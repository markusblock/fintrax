param(
    [Parameter(Mandatory = $true)][string]$CurrentPackage,
    [Parameter(Mandatory = $false)][string]$PreviousPackage,
    [Parameter(Mandatory = $true)][string]$WorkDirectory
)

$ErrorActionPreference = 'Stop'

$smokeHome = Join-Path $WorkDirectory 'home'
$isolated = Join-Path $WorkDirectory 'isolated'
$dataSentinel = Join-Path $smokeHome '.fintrax\data\installation-data-sentinel'
$backupSentinel = Join-Path $smokeHome '.fintrax\backups\installation-backup-sentinel'
$configurationSentinel = Join-Path $smokeHome '.fintrax\fintrax.properties'
New-Item -ItemType Directory -Force -Path (Split-Path $dataSentinel), (Split-Path $backupSentinel), $isolated | Out-Null
Set-Content -NoNewline -Path $dataSentinel -Value 'existing data must survive package lifecycle'
Set-Content -NoNewline -Path $backupSentinel -Value 'existing backup must survive package lifecycle'
Set-Content -NoNewline -Path $configurationSentinel -Value 'smoke.sentinel=existing configuration must survive package lifecycle'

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
}

function Install-Package([string]$Path) {
    $install = Start-Process -FilePath $Path -ArgumentList @('-quiet', '-norestart') -Wait -PassThru
    if ($install.ExitCode -ne 0) {
        throw "Fintrax installer failed with exit code $($install.ExitCode)."
    }
}

function Get-FintraxUninstallEntry {
    $registryPaths = @(
        'HKCU:\Software\Microsoft\Windows\CurrentVersion\Uninstall\*',
        'HKLM:\Software\Microsoft\Windows\CurrentVersion\Uninstall\*',
        'HKLM:\Software\WOW6432Node\Microsoft\Windows\CurrentVersion\Uninstall\*'
    )
    foreach ($registryPath in $registryPaths) {
        $entry = Get-ItemProperty -Path $registryPath -ErrorAction SilentlyContinue |
            Where-Object { $_.DisplayName -like 'Fintrax*' } |
            Select-Object -First 1
        if ($null -ne $entry) {
            return $entry
        }
    }
    return $null
}

function Get-FintraxLauncher($entry) {
    if ($entry.InstallLocation) {
        $candidate = Join-Path $entry.InstallLocation 'Fintrax.exe'
        if (Test-Path $candidate) {
            return $candidate
        }
    }
    $candidates = @(
        (Join-Path $env:LOCALAPPDATA 'Fintrax\Fintrax.exe'),
        (Join-Path $env:LOCALAPPDATA 'Programs\Fintrax\Fintrax.exe')
    )
    foreach ($candidate in $candidates) {
        if (Test-Path $candidate) {
            return $candidate
        }
    }
    throw 'Installed Fintrax launcher was not found.'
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
        $uninstall = Start-Process -FilePath $executable -ArgumentList @('/x', $productCode, '/qn', '/norestart') -Wait -PassThru
    } else {
        $uninstall = Start-Process -FilePath $executable -ArgumentList @('-uninstall', '-quiet', '-norestart') -Wait -PassThru
    }
    if ($uninstall.ExitCode -ne 0) {
        throw "Fintrax uninstaller failed with exit code $($uninstall.ExitCode)."
    }
}

function Start-FintraxSmoke($launcher) {
    $env:JAVA_TOOL_OPTIONS = "-Duser.home=$smokeHome"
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
        throw "Fintrax launcher exited during smoke launch with code $($process.ExitCode)."
    }
    & taskkill.exe /PID $process.Id /T /F | Out-Null
    Remove-Item Env:\JAVA_TOOL_OPTIONS -ErrorAction SilentlyContinue
}

if ($PreviousPackage) {
    Install-Package $PreviousPackage
    Assert-ExistingData
}

Install-Package $CurrentPackage
Assert-ExistingData
$entry = Get-FintraxUninstallEntry
if ($null -eq $entry) {
    throw 'Fintrax uninstall registry entry was not found.'
}
$launcher = Get-FintraxLauncher $entry
$runtime = Join-Path (Split-Path $launcher) 'runtime\bin\java.exe'
if (-not (Test-Path $runtime)) {
    throw "Bundled Java runtime was not found at $runtime."
}
Start-FintraxSmoke $launcher
Assert-ExistingData

Uninstall-Fintrax $entry
Assert-ExistingData
if ($null -ne (Get-FintraxUninstallEntry)) {
    throw 'Fintrax remained registered after uninstall.'
}
Write-Output 'Windows x64 EXE install/upgrade/launch/uninstall smoke check passed'
