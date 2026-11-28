param(
    [string]$OutputPath,
    [int]$Count = 100000
)

$ErrorActionPreference = "Stop"

if ([string]::IsNullOrWhiteSpace($OutputPath)) {
    $OutputPath = Join-Path $PSScriptRoot "data\words-100k.txt"
} elseif (-not [System.IO.Path]::IsPathRooted($OutputPath)) {
    $OutputPath = Join-Path $PSScriptRoot $OutputPath
}
$OutputPath = [System.IO.Path]::GetFullPath($OutputPath)

if ($Count -lt 4) {
    throw "Liczba słów musi wynosić co najmniej 4."
}

$sourcePath = Join-Path $PSScriptRoot "data\english-words-source.txt"
if (-not (Test-Path -LiteralPath $sourcePath)) {
    throw "Nie znaleziono źródłowej listy słów: $sourcePath"
}

$sourceWords = @(Get-Content -LiteralPath $sourcePath -Encoding UTF8)
$invalidSourceWords = @($sourceWords | Where-Object {
        [string]::IsNullOrWhiteSpace($_) -or $_ -notmatch "^[a-z]+$"
    })
if ($invalidSourceWords.Count -gt 0) {
    throw "Źródłowa lista zawiera puste lub niealfabetyczne wpisy."
}

$knownWords = @("caret", "carte", "cater", "crate")
$missingKnownWords = @($knownWords | Where-Object { $sourceWords -notcontains $_ })
if ($missingKnownWords.Count -gt 0) {
    throw "Źródłowa lista nie zawiera wymaganej grupy anagramów: $($missingKnownWords -join ', ')"
}

$knownWordSet = [System.Collections.Generic.HashSet[string]]::new(
    [System.StringComparer]::Ordinal)
foreach ($knownWord in $knownWords) {
    [void]$knownWordSet.Add($knownWord)
}
$availableWords = @($sourceWords | Where-Object { -not $knownWordSet.Contains($_) })
$maximumCount = $availableWords.Count + $knownWords.Count
if ($Count -gt $maximumCount) {
    throw "Liczba słów nie może przekroczyć $maximumCount dla dołączonej listy angielskiej."
}

$parent = Split-Path -Parent $OutputPath
if (-not [string]::IsNullOrWhiteSpace($parent)) {
    New-Item -ItemType Directory -Path $parent -Force | Out-Null
}

$encoding = New-Object System.Text.UTF8Encoding($false)
$writer = [System.IO.StreamWriter]::new($OutputPath, $false, $encoding)

try {
    foreach ($word in $knownWords) {
        $writer.WriteLine($word)
    }

    $remaining = $Count - $knownWords.Count
    for ($index = 0; $index -lt $remaining; $index++) {
        $writer.WriteLine($availableWords[$index])
    }
}
finally {
    $writer.Dispose()
}

Write-Host ("Wygenerowano {0:N0} angielskich słów w pliku {1}" -f $Count, (Resolve-Path $OutputPath))
