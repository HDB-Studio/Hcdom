param([switch]$Publish)

$ErrorActionPreference = 'Stop'
$projectRoot = $PSScriptRoot
$versionMatch = [regex]::Match((Get-Content -LiteralPath (Join-Path $projectRoot 'build.gradle.kts') -Raw), 'version = "([^"]+)"')
if (-not $versionMatch.Success) { throw 'Cannot read addon version.' }
$releaseVersion = $versionMatch.Groups[1].Value
$releaseRoot = Join-Path $projectRoot ('build\release-' + $releaseVersion + '-' + (Get-Date -Format 'yyyyMMdd-HHmmss-fff'))
$classRoot = Join-Path $releaseRoot 'classes'
$testRoot = Join-Path $releaseRoot 'test-classes'
$resourceRoot = Join-Path $releaseRoot 'resources'
$sourcePath = Join-Path $releaseRoot 'empty-sourcepath'
New-Item -ItemType Directory -Path $classRoot, $testRoot, $resourceRoot, $sourcePath | Out-Null

# Explicitly select one version per library; never use the mixed historic cache wildcard.
$libraryNames = @(
    'paper-api-26.2.build.116-stable.jar',
    'adventure-api-5.2.0.jar', 'adventure-key-5.2.0.jar',
    'adventure-text-minimessage-5.2.0.jar', 'adventure-text-serializer-plain-5.2.0.jar',
    'adventure-text-logger-slf4j-5.2.0.jar', 'brigadier-1.3.10.jar', 'log4j-api-2.26.1.jar',
    'adventure-text-serializer-legacy-5.2.0.jar',
    'annotations-26.1.0.jar', 'jspecify-1.0.0.jar',
    'guava-33.5.0-jre.jar', 'failureaccess-1.0.3.jar', 'gson-2.14.0.jar',
    'examination-api-1.3.0.jar', 'examination-string-1.3.0.jar',
    'snakeyaml-2.6.jar', 'slf4j-api-2.0.17.jar', 'joml-1.10.8.jar',
    'fastutil-8.5.18.jar', 'bungeecord-chat-1.21-R0.2-deprecated+build.21.jar'
)
$dependencyPaths = @($libraryNames | ForEach-Object { Join-Path $projectRoot ('build\manual-libs\' + $_) })
$dependencyPaths += Join-Path $projectRoot 'Dominion-4.9.4-release-full.jar'
$testDependencyPaths = @('mockito-core-5.20.0.jar', 'byte-buddy-1.17.7.jar', 'byte-buddy-agent-1.17.7.jar', 'objenesis-3.3.jar' |
    ForEach-Object { Join-Path $projectRoot ('build\test-libs\' + $_) })
foreach ($dependency in ($dependencyPaths + $testDependencyPaths)) {
    if (-not (Test-Path -LiteralPath $dependency -PathType Leaf)) { throw "Missing dependency: $dependency" }
}
$compilePath = $dependencyPaths -join [IO.Path]::PathSeparator
$sources = @(Get-ChildItem -LiteralPath (Join-Path $projectRoot 'src\main\java') -Recurse -Filter '*.java' | Sort-Object FullName | Select-Object -ExpandProperty FullName)
& javac -encoding UTF-8 --release 21 -proc:none -implicit:none -sourcepath $sourcePath -classpath $compilePath -d $classRoot @sources
if ($LASTEXITCODE -ne 0) { throw 'Main compilation failed.' }

$testPath = (@($classRoot) + $dependencyPaths + $testDependencyPaths) -join [IO.Path]::PathSeparator
$testSources = @(Get-ChildItem -LiteralPath (Join-Path $projectRoot 'src\test\java') -Recurse -Filter '*.java' | Sort-Object FullName | Select-Object -ExpandProperty FullName)
& javac -encoding UTF-8 --release 21 -proc:none -implicit:none -sourcepath $sourcePath -classpath $testPath -d $testRoot @testSources
if ($LASTEXITCODE -ne 0) { throw 'Test compilation failed.' }
$mockitoAgent = Join-Path $projectRoot 'build\test-libs\mockito-core-5.20.0.jar'
$testOutput = @(& java "-javaagent:$mockitoAgent" -classpath ($testRoot + [IO.Path]::PathSeparator + $testPath) cn.moonhades.dominionaddon.ReleaseRegressionTest)
$testExit = $LASTEXITCODE
$testOutput | Write-Output
[IO.File]::WriteAllLines((Join-Path $releaseRoot 'test-results.txt'), [string[]]$testOutput, [Text.UTF8Encoding]::new($false))
if ($testExit -ne 0) { throw 'Regression tests failed; no artifact published.' }

$pluginText = (Get-Content -LiteralPath (Join-Path $projectRoot 'src\main\resources\plugin.yml') -Raw).Replace('${version}', $releaseVersion)
[IO.File]::WriteAllText((Join-Path $resourceRoot 'plugin.yml'), $pluginText, [Text.UTF8Encoding]::new($false))
$jarName = '[领地附属]DominionMoonHadesAddon-' + $releaseVersion + '.jar'
$jarPath = Join-Path $releaseRoot $jarName
& jar --create --file $jarPath -C $classRoot . -C $resourceRoot .
if ($LASTEXITCODE -ne 0) { throw 'JAR creation failed.' }

Add-Type -AssemblyName System.IO.Compression.FileSystem
$archive = [IO.Compression.ZipFile]::OpenRead($jarPath)
try {
    $classCount = 0
    foreach ($entry in $archive.Entries) {
        if ($entry.FullName.EndsWith('/')) { continue }
        if ($entry.FullName.EndsWith('.class') -and $entry.FullName.StartsWith('cn/moonhades/dominionaddon/')) {
            if ($entry.FullName -match 'Test|SelfTest') { throw "Test class in release: $($entry.FullName)" }
            $stream = $entry.Open()
            try {
                $bytes = [IO.MemoryStream]::new()
                $stream.CopyTo($bytes)
                $classData = $bytes.ToArray()
                $bytes.Dispose()
                if ($classData[6] -ne 0 -or $classData[7] -ne 65) { throw "Not Java 21 bytecode: $($entry.FullName)" }
                $constantPoolText = [Text.Encoding]::UTF8.GetString($classData)
                if ($constantPoolText -match 'dispatchCommand|getConsoleSender|performCommand|saveDefaultConfig') {
                    throw "Forbidden command/config API in $($entry.FullName)"
                }
            } finally { $stream.Dispose() }
            $classCount++
        } elseif ($entry.FullName -notin @('plugin.yml', 'META-INF/MANIFEST.MF')) {
            throw "Unexpected release entry: $($entry.FullName)"
        }
    }
} finally { $archive.Dispose() }
Write-Output "JAR_CHECK_OK classes=$classCount Java=21 no-bundled-dependencies no-console-commands"
Get-FileHash -LiteralPath $jarPath -Algorithm SHA256 | Format-List Path,Hash
if ($Publish) {
    $workspaceRoot = Split-Path (Split-Path $projectRoot -Parent) -Parent
    $outputPath = Join-Path (Join-Path $workspaceRoot 'outputs') $jarName
    if (Test-Path -LiteralPath $outputPath) { throw 'Release already exists; refusing to overwrite.' }
    Copy-Item -LiteralPath $jarPath -Destination $outputPath
    Write-Output "PUBLISHED: $outputPath"
}
Write-Output "BUILD_DIRECTORY: $releaseRoot"
