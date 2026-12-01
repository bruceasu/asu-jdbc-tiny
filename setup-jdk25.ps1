param(
    [string]$JdkPath = $env:JAVA_HOME
)

$ErrorActionPreference = 'Stop'

if (-not $JdkPath) {
    throw 'Set JAVA_HOME or pass -JdkPath with the path to a JDK 25 or later.'
}

$jdkDirectory = (Resolve-Path -LiteralPath $JdkPath).Path
$jdkRelease = Join-Path $jdkDirectory 'release'
$jdkCompiler = Join-Path $jdkDirectory 'bin\javac.exe'
if (-not (Test-Path -LiteralPath $jdkCompiler -PathType Leaf) -or
    -not (Test-Path -LiteralPath $jdkRelease -PathType Leaf)) {
    throw "No JDK found at $jdkDirectory"
}

$javaVersion = Select-String -LiteralPath $jdkRelease -Pattern '^JAVA_VERSION="([0-9]+)' |
    Select-Object -First 1
if (-not $javaVersion -or [int]$javaVersion.Matches[0].Groups[1].Value -lt 25) {
    throw "JDK 25 or later is required. Check $jdkDirectory."
}

$env:JAVA_HOME = $jdkDirectory
$env:PATH = "$(Join-Path $jdkDirectory 'bin');$env:PATH"
& (Join-Path $jdkDirectory 'bin\java.exe') -version
