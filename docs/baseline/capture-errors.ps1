# Fase 0 - Captura empirica dos corpos de erro HTTP (Pendencia P5 + matriz 9.2)
# Requer API em http://localhost:8080 (perfil test). PS 5.1 compatible.
$ErrorActionPreference = "Continue"
$base = "http://localhost:8080"
$outDir = "docs\baseline\http-errors"
New-Item -ItemType Directory -Force -Path $outDir | Out-Null

Add-Type -AssemblyName System.Net.Http
$client = New-Object System.Net.Http.HttpClient
$client.Timeout = [TimeSpan]::FromSeconds(15)

function Get-StatusLine([System.Net.Http.HttpResponseMessage]$resp) {
    return "HTTP/$([int]$resp.RequestMessage.VersionMajor).$([int]$resp.RequestMessage.VersionMinor) $([int]$resp.StatusCode) $($resp.ReasonPhrase)"
}

$cases = @(
    @{ name = "401-sem-token"; url = "/user/me"; method = "GET" },
    @{ name = "401-token-invalido"; url = "/user/me"; method = "GET"; auth = "Bearer invalid-token" },
    @{ name = "401-rota-admin-sem-token"; url = "/admin"; method = "GET" },
    @{ name = "401-admin-me-sem-token"; url = "/admin/me"; method = "GET" },
    @{ name = "404-rota-inexistente"; url = "/rota-que-nao-existe"; method = "GET" },
    @{ name = "405-metodo-errado"; url = "/user/me"; method = "DELETE" },
    @{ name = "400-body-vazio"; url = "/user/auth"; method = "POST"; body = "{}" },
    @{ name = "415-media-type-errado"; url = "/user/auth"; method = "POST"; body = "x"; contentType = "text/plain" },
    @{ name = "200-health"; url = "/actuator/health"; method = "GET" }
)

$report = @()
foreach ($c in $cases) {
    $req = New-Object System.Net.Http.HttpRequestMessage
    $req.Method = New-Object System.Net.Http.HttpMethod($c.method)
    $req.RequestUri = "$base$($c.url)"
    if ($c.auth) { $req.Headers.TryAddWithoutValidation("Authorization", $c.auth) | Out-Null }
    if ($c.body -ne $null) {
        $req.Content = New-Object System.Net.Http.StringContent($c.body, [System.Text.Encoding]::UTF8, $(if ($c.contentType) { $c.contentType } else { "application/json" }))
    }
    try {
        $resp = $client.SendAsync($req).Result
        $bodyText = $resp.Content.ReadAsStringAsync().Result
        $hdrs = ($resp.Headers.GetEnumerator() | ForEach-Object { "$($_.Key): $(($_.Value) -join ', ')" }) + ($resp.Content.Headers.GetEnumerator() | ForEach-Object { "$($_.Key): $(($_.Value) -join ', ')" })
        $statusLine = Get-StatusLine $resp
        $code = [int]$resp.StatusCode
        $resp.Dispose()
    } catch {
        $bodyText = "FALHA NA REQUISICAO: $($_.Exception.Message)"
        $hdrs = @()
        $statusLine = "ERR"
        $code = 0
    }
    $entry = "### $($c.name)`n- URL: $($c.url) ($($c.method))`n- Status: $statusLine`n- Headers:`n``````text`n$($hdrs -join "`n")`n```````n- Body:`n``````text`n$bodyText`n```````n"
    $report += $entry
    $entry | Out-File -Encoding utf8 (Join-Path $outDir "$($c.name).md")
    Write-Output "$($c.name) -> $code"
}

# Caso 429 rate-limit: dispara 35 requests na mesma rota para estourar a janela 30/60s
try {
    $last = $null
    for ($i = 1; $i -le 35; $i++) {
        $req = New-Object System.Net.Http.HttpRequestMessage([System.Net.Http.HttpMethod]::Post, "$base/user/auth/refresh")
        $req.Content = New-Object System.Net.Http.StringContent("{}", [System.Text.Encoding]::UTF8, "application/json")
        $last = $client.SendAsync($req).Result
        $lastBody = $last.Content.ReadAsStringAsync().Result
        if ([int]$last.StatusCode -eq 429) { break }
        $last.Dispose()
    }
    if ($last -and [int]$last.StatusCode -eq 429) {
        $hdrs = ($last.Headers.GetEnumerator() | ForEach-Object { "$($_.Key): $(($_.Value) -join ', ')" })
        $entry = "### 429-rate-limit`n- URL: /user/auth/refresh (POST) x35`n- Status: $(Get-StatusLine $last)`n- Headers:`n``````text`n$($hdrs -join "`n")`n```````n- Body:`n``````text`n$lastBody`n```````n"
        $report += $entry
        $entry | Out-File -Encoding utf8 (Join-Path $outDir "429-rate-limit.md")
        Write-Output "429-rate-limit -> 429"
    } else {
        Write-Output "429-rate-limit -> NAO ATINGIDO (rate-limit pode estar desativado no perfil test)"
    }
    if ($last) { $last.Dispose() }
} catch {
    Write-Output "429-rate-limit -> ERRO: $($_.Exception.Message)"
}

$report -join "`n`n---`n`n" | Out-File -Encoding utf8 (Join-Path $outDir "README.md")
Write-Output "Captura concluida em $outDir"
