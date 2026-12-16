param([ValidateSet('project', 'example')][string]$Agent = 'project')
$ErrorActionPreference = 'Stop'
$demoRoot = $PSScriptRoot
$projectRoot = Split-Path -Parent $demoRoot
if (-not $env:JAVA_HOME -or -not (Test-Path -LiteralPath (Join-Path $env:JAVA_HOME 'bin/javac.exe'))) {
    throw 'Set JAVA_HOME to your JDK 17 directory before running setup.'
}
New-Item -ItemType Directory -Force -Path (Join-Path $demoRoot 'results') | Out-Null
Push-Location (Join-Path $projectRoot 'backend')
try {
    if ($Agent -eq 'example') {
        & ./mvnw.cmd -B -f ../course-demo/java-example/pom.xml package
    } else {
        & ./mvnw.cmd -B package
    }
    if ($LASTEXITCODE -ne 0) { throw 'Java build or tests failed.' }
} finally { Pop-Location }
if ($Agent -eq 'example') {
    $demoJar = Join-Path $demoRoot 'java-example/target/my-agent.jar'
    $demoImage = 'java-agent-eval:example'
} else {
    $demoJar = Join-Path $projectRoot 'backend/target/backend-0.0.1-SNAPSHOT.jar'
    $demoImage = 'java-agent-eval:course'
}
Copy-Item -LiteralPath $demoJar -Destination (Join-Path $demoRoot 'my-agent.jar')
& docker build -t $demoImage $demoRoot
if ($LASTEXITCODE -ne 0) { throw 'Evaluation image build failed. Check that Docker Desktop is running.' }
Write-Host "Built $demoImage. Follow course-demo/README.md for the local preflight."
