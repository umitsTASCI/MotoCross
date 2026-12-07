# MotoCross fidelity research helper (Windows).
#
# Calls Exa's /search endpoint and prints a compact, citeable digest so a
# research session records facts and URLs without pulling whole pages into an
# agent's context. The key is read from EXA_API_KEY and never written to disk.
#
#   pwsh tools/fidelity/research.ps1 -Query "2024 KTM 390 Duke owner's manual shift light" `
#        [-Focus "shift warning light RPM1 RPM2"] [-Num 3] [-Chars 340] [-Save file.json]
param(
    [Parameter(Mandatory = $true)][string]$Query,
    [string]$Focus,
    [int]$Num = 3,
    [int]$Chars = 340,
    [string]$Save
)

if (-not $env:EXA_API_KEY) { Write-Error 'EXA_API_KEY is not set'; exit 2 }

$contents = if ($Focus) {
    @{ highlights = @{ query = $Focus; highlightsPerUrl = 2; numSentences = 2 } }
} else {
    @{ highlights = $true }
}
$payload = @{ query = $Query; numResults = $Num; contents = $contents } | ConvertTo-Json -Depth 6
try {
    $res = Invoke-RestMethod -Uri 'https://api.exa.ai/search' -Method Post `
        -Headers @{ 'x-api-key' = $env:EXA_API_KEY } -ContentType 'application/json' `
        -Body $payload -TimeoutSec 45
} catch {
    Write-Error "exa request failed: $($_.Exception.Message)"
    exit 1
}

$digest = @($res.results | ForEach-Object {
    [pscustomobject]@{
        title      = $_.title
        url        = $_.url
        published  = $_.publishedDate
        highlights = @($_.highlights | ForEach-Object { ($_ -replace '\s+', ' ').Trim() } |
            ForEach-Object { if ($_.Length -gt $Chars) { $_.Substring(0, $Chars) } else { $_ } })
    }
})
if ($Save) {
    [pscustomobject]@{ query = $Query; focus = $Focus; results = $digest } |
        ConvertTo-Json -Depth 6 | Set-Content -Encoding utf8 $Save
}
$digest | ConvertTo-Json -Depth 6
