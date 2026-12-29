$ErrorActionPreference = "Stop"
$rows = Get-Content "docs\baseline\couplings-raw.json" -Raw | ConvertFrom-Json
$page = @($rows | Where-Object { $_.tipos -like '*Page*' }).Count
$sort = @($rows | Where-Object { $_.tipos -like '*Sort*' }).Count
$m = ($rows | ForEach-Object { $_.membros_chamados -split ', ' } | Where-Object { $_ } | Sort-Object -Unique) -join ', '

$lines = @()
$lines += '# Fase 0 - Matriz de acoplamentos do nucleo (secao 6.5.1)'
$lines += ''
$lines += '> Gerado em 29/12/2026 por varredura de `src/main/java` nos caminhos `**/domain/**` e `**/application/**`.'
$lines += '> Total: **75 arquivos** (domain 20 - application 55). Corresponde a auditoria do plano (secao 1.1).'
$lines += ''
$lines += '## Resumo por tipo de vazamento'
$lines += ''
$lines += '| Vazamento | Arquivos |'
$lines += '|---|---|'
$lines += "| `org.springframework.data.domain.Page<T>` | $page |"
$lines += "| `org.springframework.data.domain.Sort` | $sort |"
$lines += '| `org.springframework.web.socket.WebSocketSession` | 1 (`features/admin/application/port/AdminSessionRepository`) |'
$lines += '| `jakarta.annotation.Nullable` | 1 (`shared/application/port/AuditService`) |'
$lines += ''
$lines += '## Membros de Page/Sort chamados no nucleo (uniao)'
$lines += ''
$lines += '```text'
$lines += $m
$lines += '```'
$lines += ''
$lines += '> Observacao: mappers de infrastructure tambem chamam getNumber/getSize/getTotalElements/getTotalPages/getSort,'
$lines += '> mas ficam fora do nucleo e fazem o mapeamento PageResult x Page na Fase 1.'
$lines += ''
$lines += '## Matriz arquivo a arquivo'
$lines += ''
$lines += '| # | Camada | Arquivo | Tipos usados | Imports proibidos | Membros chamados |'
$lines += '|---|---|---|---|---|---|'
$i = 0
foreach ($r in ($rows | Sort-Object camada, tipos, file)) {
    $i++
    $f = $r.file -replace '^com/letraaletra/api/', ''
    $lines += "| $i | $($r.camada) | ``$f`` | $($r.tipos) | ``$($r.imports)`` | $($r.membros_chamados) |"
}
$lines | Out-File -Encoding utf8 "docs\baseline\coupling-matrix.md"
Write-Output "gerado docs\baseline\coupling-matrix.md com $i itens"
