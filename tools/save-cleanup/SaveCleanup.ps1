param(
    [string]$SaveRoot = "C:\Users\mribb\OneDrive\Emulator Configs and Saves\saves",
    [string]$RomRoot = "C:\Users\mribb\OneDrive\Emulator Configs and Saves\roms",
    [switch]$Apply
)

$ErrorActionPreference = "Stop"
$stamp = Get-Date -Format "yyyyMMdd-HHmmss"
$backupRoot = Join-Path (Split-Path $SaveRoot -Parent) "saves-backup-$stamp"
$plan = @()

function Add-Plan($from, $to, $reason) {
    $script:plan += [pscustomobject]@{ From = $from; To = $to; Reason = $reason }
}

if (-not (Test-Path -LiteralPath $SaveRoot)) {
    throw "Save root not found: $SaveRoot"
}

# Loose files at the save root should move into a matching ES-DE system folder when possible.
Get-ChildItem -LiteralPath $SaveRoot -File | ForEach-Object {
    $base = [IO.Path]::GetFileNameWithoutExtension($_.Name)
    $match = Get-ChildItem -LiteralPath $RomRoot -Directory | ForEach-Object {
        Get-ChildItem -LiteralPath $_.FullName -File -ErrorAction SilentlyContinue |
            Where-Object { [IO.Path]::GetFileNameWithoutExtension($_.Name) -eq $base } |
            Select-Object -First 1
    } | Select-Object -First 1
    if ($match) {
        $system = Split-Path (Split-Path $match.FullName -Parent) -Leaf
        Add-Plan $_.FullName (Join-Path (Join-Path $SaveRoot $system) $_.Name) "Move loose save into ES-DE system folder"
    } else {
        Add-Plan $_.FullName (Join-Path (Join-Path $SaveRoot "_unmatched") $_.Name) "No ROM basename match"
    }
}

# Rename non-ES-DE aliases.
$aliases = @{ dc = "dreamcast" }
foreach ($alias in $aliases.Keys) {
    $from = Join-Path $SaveRoot $alias
    $to = Join-Path $SaveRoot $aliases[$alias]
    if (Test-Path -LiteralPath $from) {
        Add-Plan $from $to "Rename save folder to ES-DE system name"
    }
}

# Keep emulator config trees, but copy game saves into the mirrored layout.
$pspSaveData = Join-Path $SaveRoot "psp\SAVEDATA"
if (Test-Path -LiteralPath $pspSaveData) {
    Get-ChildItem -LiteralPath $pspSaveData -Directory | ForEach-Object {
        Add-Plan $_.FullName (Join-Path (Join-Path $SaveRoot "psp") $_.Name) "Mirror PSP savedata folder"
    }
}

$plan | Format-Table -AutoSize
$planPath = Join-Path $PSScriptRoot "cleanup-plan-$stamp.json"
$plan | ConvertTo-Json | Set-Content -LiteralPath $planPath
Write-Output "Wrote plan to $planPath"

if (-not $Apply) {
    Write-Output "Dry run only. Re-run with -Apply after reviewing the plan. No files were moved."
    exit 0
}

Write-Output "Backing up saves to $backupRoot"
Copy-Item -LiteralPath $SaveRoot -Destination $backupRoot -Recurse -Force

foreach ($item in $plan) {
    $destParent = Split-Path $item.To -Parent
    New-Item -ItemType Directory -Path $destParent -Force | Out-Null
    if (Test-Path -LiteralPath $item.From) {
        Move-Item -LiteralPath $item.From -Destination $item.To -Force
    }
}

Write-Output "Cleanup applied. Backup is at $backupRoot"
