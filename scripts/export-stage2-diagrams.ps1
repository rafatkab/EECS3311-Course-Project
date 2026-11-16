param(
    [string]$UmletJar = $env:UMLET_JAR,
    [switch]$IncludePng
)
$ErrorActionPreference = 'Stop'
$repoRoot = Split-Path -Parent $PSScriptRoot
$diagramRoot = Join-Path $repoRoot 'documentation/diagrams/stage2'
if (-not $UmletJar) {
    $candidate = Join-Path ([Environment]::GetFolderPath('UserProfile')) 'Downloads/Umlet/umlet.jar'
    if (Test-Path -LiteralPath $candidate) { $UmletJar = $candidate }
}
if (-not $UmletJar -or -not (Test-Path -LiteralPath $UmletJar)) {
    throw 'Supply -UmletJar with the path to UMLet 15.1 umlet.jar, or set UMLET_JAR.'
}
$UmletJar = (Resolve-Path -LiteralPath $UmletJar).Path
function Convert-UmlFile([string]$Source, [string]$Format, [string]$Target) {
    # Windows PowerShell treats Java logging warnings as error records.
    $previousPreference = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    try {
        $conversion = & java '-Djava.awt.headless=true' -jar $UmletJar '-action=convert' "-format=$Format" "-filename=$Source" "-output=$Target" 2>&1
        $conversionExit = $LASTEXITCODE
    } finally { $ErrorActionPreference = $previousPreference }
    if ($conversionExit -ne 0 -or -not (Test-Path -LiteralPath $Target)) {
        throw "UMLet could not export $Source as $Format. $conversion"
    }
    if ($Format -eq 'svg') {
        $rendered = Get-Content -LiteralPath $Target -Raw
        if ($rendered -match 'ParseException|Unknown part after|The duration of a self message|Encountered unexpected token|Was expecting one of:') {
            throw "UMLet rendered a syntax error in $Source. Inspect $Target before continuing."
        }
    }
}
function Align-SequenceFrames([string]$Source, [string]$SvgPath) {
    # UMLet computes sequence dimensions from message wrapping. Measure that first
    # rendering instead of assuming a fixed height and letting frames overlap.
    [xml]$native = Get-Content -LiteralPath $Source -Raw -Encoding UTF8
    $frames = @($native.diagram.element | Where-Object { $_.id -eq 'UMLSequenceAllInOne' })
    if ($frames.Count -lt 1) { return $false }
    [xml]$svg = Get-Content -LiteralPath $SvgPath -Raw -Encoding UTF8
    $nextY = 20
    foreach ($frame in $frames) {
        $transform = 'translate(' + $frame.coordinates.x + ',' + $frame.coordinates.y + ')'
        $groups = $svg.SelectNodes('//*[local-name()="g"][@transform="' + $transform + '"]')
        $bounds = $null
        foreach ($group in $groups) {
            $clipped = $group.SelectSingleNode('.//*[@clip-path]')
            if (-not $clipped) { continue }
            $clipId = [regex]::Match($clipped.GetAttribute('clip-path'), 'url\(#([^)]*)\)').Groups[1].Value
            $clip = $svg.SelectSingleNode('//*[local-name()="clipPath"][@id="' + $clipId + '"]/*[local-name()="path"]')
            if (-not $clip) { continue }
            $bounds = [regex]::Match($clip.GetAttribute('d'), 'M0 0 L0 ([\d.]+) L([\d.]+)')
            if ($bounds.Success) { break }
        }
        if (-not $bounds -or -not $bounds.Success) { throw "Cannot measure sequence frame in $Source" }
        $height = [int][Math]::Ceiling([double]$bounds.Groups[1].Value)
        $width = [int][Math]::Ceiling([double]$bounds.Groups[2].Value)
        $frame.coordinates.x = '20'
        $frame.coordinates.y = [string]$nextY
        $frame.coordinates.w = [string]$width
        $frame.coordinates.h = [string]$height
        $nextY += $height + 80
    }
    $native.Save($Source)
    return $true
}
$formats = @('svg', 'pdf')
if ($IncludePng) { $formats += 'png' }
$manifest = Get-Content -LiteralPath (Join-Path $diagramRoot 'manifest.json') -Raw | ConvertFrom-Json
foreach ($artifact in $manifest.artifacts) {
    $source = Join-Path $diagramRoot $artifact.file
    foreach ($format in $formats) {
        $target = [System.IO.Path]::ChangeExtension($source, $format)
        Convert-UmlFile $source $format $target
        if ($format -eq 'svg' -and (Align-SequenceFrames $source $target)) {
            Convert-UmlFile $source $format $target
        }
        Write-Output "Exported $([System.IO.Path]::GetFileName($source)) -> $format"
    }
}
