$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $MyInvocation.MyCommand.Path
$out = Join-Path $root "out"
if (Test-Path $out) { Remove-Item $out -Recurse -Force }
New-Item -ItemType Directory -Path $out | Out-Null

$data = Join-Path $root "data\words-100k.txt"
if (-not (Test-Path -LiteralPath $data)) {
    & (Join-Path $root "generate-word-dataset.ps1") -OutputPath $data -Count 100000
    if ($LASTEXITCODE -ne 0) {
        throw "Generowanie słownika benchmarkowego nie powiodło się."
    }
}

$sources = Get-ChildItem -Path (Join-Path $root "code") -Recurse -Filter "*.java" | ForEach-Object { $_.FullName }
javac --release 21 -d $out $sources
if ($LASTEXITCODE -ne 0) {
    throw "Kompilacja przykładów nie powiodła się."
}

Write-Host "`n--- AnagramSolver ---" -ForegroundColor Cyan
java -cp $out _05_kolekcje._09_projekt.code.AnagramSolver
if ($LASTEXITCODE -ne 0) {
    throw "Uruchomienie AnagramSolver nie powiodło się."
}

Write-Host "`n--- AnagramBenchmark ---" -ForegroundColor Cyan
java -cp $out _05_kolekcje._09_projekt.code.AnagramBenchmark $data crate 3
if ($LASTEXITCODE -ne 0) {
    throw "Uruchomienie AnagramBenchmark nie powiodło się."
}

