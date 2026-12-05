# One-time M0.1 setup: verify Maven, generate the wrapper, run the acceptance checks.
$ErrorActionPreference = "Stop"
[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
Set-Location (Split-Path $PSScriptRoot -Parent)

function Assert-Ok($step) {
    if ($LASTEXITCODE -ne 0) { throw "FAILED: $step (exit code $LASTEXITCODE)" }
}

if (-not $env:JAVA_HOME) {
    $env:JAVA_HOME = Split-Path (Split-Path (Get-Command javac).Source)
}
if (-not (Test-Path "$env:JAVA_HOME\bin\javac.exe")) {
    throw "JAVA_HOME does not point to a JDK: $env:JAVA_HOME"
}

$ver  = "3.9.16"
$work = Join-Path $env:TEMP "bondsphere-bootstrap"
New-Item -ItemType Directory -Force $work | Out-Null
$zip  = Join-Path $work "apache-maven-$ver-bin.zip"

Write-Host "1. Downloading Maven $ver and Apache's SHA-512"
Invoke-WebRequest -UseBasicParsing "https://dlcdn.apache.org/maven/maven-3/$ver/binaries/apache-maven-$ver-bin.zip" -OutFile $zip
Invoke-WebRequest -UseBasicParsing "https://downloads.apache.org/maven/maven-3/$ver/binaries/apache-maven-$ver-bin.zip.sha512" -OutFile "$zip.sha512"

$expected = ((Get-Content "$zip.sha512" -Raw).Trim() -split "\s+")[0]
$actual   = (Get-FileHash $zip -Algorithm SHA512).Hash
if ($actual -ne $expected) { throw "SHA-512 MISMATCH. Do not continue." }
$sha256 = (Get-FileHash $zip -Algorithm SHA256).Hash.ToLower()
Write-Host "   SHA-512 verified. Derived SHA-256: $sha256"

Write-Host "2. Generating the Maven Wrapper with a temporary Maven"
Expand-Archive $zip -DestinationPath $work -Force
$mvn = Join-Path $work "apache-maven-$ver\bin\mvn.cmd"
& $mvn -B -C -N "org.apache.maven.plugins:maven-wrapper-plugin:3.3.4:wrapper" "-Dmaven=$ver" "-Dtype=only-script" "-DdistributionSha256Sum=$sha256"
Assert-Ok "wrapper generation"
if (-not (Select-String -Path .mvn\wrapper\maven-wrapper.properties -SimpleMatch "distributionSha256Sum=$sha256" -Quiet)) {
    throw "Checksum is missing from maven-wrapper.properties"
}

Write-Host "3. Clean build and test"
$out = & .\mvnw.cmd -B -C clean verify
$out
Assert-Ok "clean verify"
if (-not ($out -match "Tests run: [1-9]\d*, Failures: 0, Errors: 0, Skipped: 0")) { throw "Expected passing tests" }
$banner = & java -jar target\bondsphere-0.1.0.jar
Assert-Ok "run jar"
if ($banner -ne "BondSphere 0.1.0") { throw "Unexpected output: $banner" }
$first = (Get-FileHash target\bondsphere-0.1.0.jar).Hash

Write-Host "4. Reproducibility"
& .\mvnw.cmd -B -q clean verify
Assert-Ok "second build"
if ($first -ne (Get-FileHash target\bondsphere-0.1.0.jar).Hash) { throw "Jar differs between two builds" }

Write-Host "5. Build must fail with zero tests"
$tests = "tests\java"
Move-Item $tests "$tests.off"
try {
    $out = & .\mvnw.cmd -B clean verify
    $code = $LASTEXITCODE
} finally {
    Move-Item "$tests.off" $tests
}
if ($code -eq 0 -or -not ($out -match "No tests")) { $out; throw "Zero-test guard did not behave as expected" }

& .\mvnw.cmd -B -q clean verify
Assert-Ok "final build"
Write-Host "SETUP PASSED: tests green, reproducible jar, zero-test guard works."
