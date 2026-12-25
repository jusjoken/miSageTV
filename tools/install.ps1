param(
    [Parameter(Mandatory=$true)][string]$Zip,
    [string]$SageRoot = 'C:\Program Files\SageTV\SageTV'
)
$ErrorActionPreference = 'Stop'
$Zip = [IO.Path]::GetFullPath($Zip)
$SageRoot = [IO.Path]::GetFullPath($SageRoot)
$stage = Join-Path (Split-Path -Parent $Zip) 'miStageTV-install-stage'
if (Test-Path -LiteralPath $stage) { throw "Staging directory exists: $stage" }
$protected = @(Get-ChildItem -LiteralPath (Join-Path $SageRoot 'STVs\SageTV7') -Filter '*.xml' -File |
    ForEach-Object { $_.FullName })
$protected += (Join-Path $SageRoot 'STVs\SageTV7\Themes\Standard\theme.properties')
$hashes = @{}
foreach ($path in $protected) { $hashes[$path] = (Get-FileHash -LiteralPath $path -Algorithm SHA256).Hash }
Expand-Archive -LiteralPath $Zip -DestinationPath $stage
$manifest = Get-Content -LiteralPath (Join-Path $stage '_manifest.json') -Raw | ConvertFrom-Json
foreach ($file in $manifest.files) {
    $src = [IO.Path]::GetFullPath((Join-Path $stage $file.path))
    $dest = [IO.Path]::GetFullPath((Join-Path $SageRoot $file.path))
    if (!$src.StartsWith($stage + '\', [StringComparison]::OrdinalIgnoreCase) -or
        !$dest.StartsWith($SageRoot + '\', [StringComparison]::OrdinalIgnoreCase)) {
        throw "Invalid package path: $($file.path)"
    }
    if ((Get-FileHash -LiteralPath $src -Algorithm SHA256).Hash -ne $file.sha256) {
        throw "Staged hash mismatch: $($file.path)"
    }
    if ((Test-Path -LiteralPath $dest) -and
        (Get-FileHash -LiteralPath $dest -Algorithm SHA256).Hash -ne $file.sha256) {
        throw "Existing file differs; refusing overwrite: $dest"
    }
}
foreach ($file in $manifest.files) {
    $src = Join-Path $stage $file.path
    $dest = Join-Path $SageRoot $file.path
    if (!(Test-Path -LiteralPath $dest)) {
        [IO.Directory]::CreateDirectory((Split-Path -Parent $dest)) | Out-Null
        [IO.File]::Copy($src, $dest, $false)
    }
    if ((Get-FileHash -LiteralPath $dest -Algorithm SHA256).Hash -ne $file.sha256) {
        throw "Installed hash mismatch: $dest"
    }
}
foreach ($path in $protected) {
    if ((Get-FileHash -LiteralPath $path -Algorithm SHA256).Hash -ne $hashes[$path]) {
        throw "Protected STV/theme changed: $path"
    }
}
Write-Output "miStageTV installed and hash-verified: $($manifest.files.Count) files; existing STVs/themes unchanged."
Remove-Item -LiteralPath $stage -Recurse -Force
