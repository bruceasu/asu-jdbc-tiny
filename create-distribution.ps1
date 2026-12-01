param(
    [ValidatePattern('^[0-9A-Za-z][0-9A-Za-z.+_-]*$')]
    [string]$Version
)

$ErrorActionPreference = 'Stop'

if (-not $Version) {
    $pom = [xml](Get-Content -LiteralPath (Join-Path $PSScriptRoot 'pom.xml') -Raw)
    $Version = $pom.project.version
}

$jar = Join-Path $PSScriptRoot "target\asu-jdbc-tiny-$Version.jar"
$readme = Join-Path $PSScriptRoot 'README.md'
$archive = Join-Path $PSScriptRoot "target\asu-jdbc-tiny-$Version-dist.zip"
if (-not (Test-Path -LiteralPath $jar -PathType Leaf)) {
    throw "JAR not found at $jar. Run build.ps1 first."
}

$temporaryArchive = Join-Path (Split-Path -Parent $archive) "asu-jdbc-tiny-$Version-$([Guid]::NewGuid()).zip"
try {
    Compress-Archive -LiteralPath @($jar, $readme) -DestinationPath $temporaryArchive
    if ([IO.File]::Exists($archive)) {
        [IO.File]::Replace($temporaryArchive, $archive, [NullString]::Value)
    } else {
        [IO.File]::Move($temporaryArchive, $archive)
    }
} finally {
    [IO.File]::Delete($temporaryArchive)
}
Write-Output $archive
