param([Parameter(Mandatory=$true)][string]$Python)
$ErrorActionPreference='Stop'
$faceRoot=$PSScriptRoot
$modelRoot=Join-Path $faceRoot 'models'
$manifest=Get-Content -LiteralPath (Join-Path $faceRoot 'models.lock.json') -Raw | ConvertFrom-Json
New-Item -ItemType Directory -Force -Path $modelRoot | Out-Null
foreach ($model in $manifest.models) {
    $target=Join-Path $modelRoot $model.name
    if (!(Test-Path -LiteralPath $target)) {
        $source="https://media.githubusercontent.com/media/opencv/opencv_zoo/$($manifest.revision)/models/$($model.directory)/$($model.name)"
        Invoke-WebRequest -Uri $source -OutFile $target -TimeoutSec 120
    }
    if ((Get-Item -LiteralPath $target).Length -ne $model.bytes -or (Get-FileHash -LiteralPath $target -Algorithm SHA256).Hash.ToLowerInvariant() -ne $model.sha256) {
        throw "Model integrity mismatch: $($model.name); no runtime started."
    }
    $licenseSource="https://raw.githubusercontent.com/opencv/opencv_zoo/$($manifest.revision)/models/$($model.directory)/LICENSE"
    Invoke-WebRequest -Uri $licenseSource -OutFile (Join-Path $modelRoot "$($model.directory)-LICENSE.txt") -TimeoutSec 30
    Write-Output "Verified model: $($model.name)"
}
$environment=Join-Path $faceRoot '.venv'
$runtime=Join-Path $environment 'Scripts\python.exe'
if (!(Test-Path -LiteralPath $runtime)) {
    & $Python -m venv --copies $environment
    if ($LASTEXITCODE) { throw 'Isolated Python environment creation failed.' }
}
& $runtime -m pip install --disable-pip-version-check --index-url https://pypi.org/simple --only-binary=:all: -r (Join-Path $faceRoot 'requirements.txt')
if ($LASTEXITCODE) { throw 'SFace runtime installation failed.' }
& $runtime -m pip check
if ($LASTEXITCODE) { throw 'SFace dependency validation failed.' }
Push-Location $faceRoot
try {
    & $runtime -m unittest -v test_sface_engine
    if ($LASTEXITCODE) { throw 'SFace unit tests failed.' }
    & $runtime verify_installation.py
    if ($LASTEXITCODE) { throw 'SFace model runtime check failed.' }
} finally { Pop-Location }
