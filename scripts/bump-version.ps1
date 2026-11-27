param(
    [string]$Root = (Split-Path -Parent $PSScriptRoot)
)

$ErrorActionPreference = 'Stop'
$root = (Resolve-Path $Root).Path
$versionFile = Join-Path $root 'version.txt'

if (Test-Path $versionFile) {
    $current = (Get-Content $versionFile -Raw).Trim()
} else {
    $pom = Get-Content (Join-Path $root 'pom.xml') -Raw
    if ($pom -notmatch '<version>(\d+\.\d+\.\d+)</version>') {
        throw 'Cannot determine the current version from version.txt or pom.xml'
    }
    $current = $matches[1]
}

if ($current -notmatch '^(\d+)\.(\d+)\.(\d+)$') {
    throw "Unsupported version format: $current"
}
$next = "$($matches[1]).$($matches[2]).$([int]$matches[3] + 1)"

$files = @(
    'pom.xml',
    'api/pom.xml',
    'core/pom.xml',
    'stubs/pom.xml',
    'versions/v26_2/pom.xml',
    'plugin/pom.xml',
    'build.gradle.kts',
    'api/build.gradle.kts',
    'AGENTS.md',
    'CLAUDE.md'
)

$utf8 = New-Object System.Text.UTF8Encoding($false)
foreach ($relative in $files) {
    $path = Join-Path $root $relative
    if (-not (Test-Path $path)) { continue }
    $text = [System.IO.File]::ReadAllText($path)
    if ($text.Contains($current)) {
        $text = $text.Replace($current, $next)
        [System.IO.File]::WriteAllText($path, $text, $utf8)
        Write-Output "updated $relative"
    }
}

[System.IO.File]::WriteAllText($versionFile, $next, $utf8)
Write-Output $next
