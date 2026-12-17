<#
.SYNOPSIS
    Local stack shortcuts for Windows; the same commands as the Makefile.

.EXAMPLE
    .\infra\stack.ps1 up              # start the stack in the background
    .\infra\stack.ps1 up -Kibana      # ...plus Kibana
    .\infra\stack.ps1 down            # stop the stack, keep the data
    .\infra\stack.ps1 reset           # stop the stack and delete all data (volumes)
    .\infra\stack.ps1 logs            # follow the logs of every service
    .\infra\stack.ps1 logs kafka      # follow the logs of one service
#>
param(
    [Parameter(Mandatory, Position = 0)]
    [ValidateSet('up', 'down', 'reset', 'logs')]
    [string] $Command,

    [Parameter(Position = 1)]
    [string] $Service,

    [switch] $Kibana
)

# No $ErrorActionPreference = 'Stop': docker writes progress to stderr, which Windows PowerShell
# would treat as an error when output is redirected. Docker's exit code is passed on instead.
$composeFile = Join-Path $PSScriptRoot 'docker-compose.yml'
$compose = @('compose', '-f', $composeFile)
# Include Kibana in down, reset and logs so it is never left running.
$all = $compose + @('--profile', 'kibana')

switch ($Command) {
    'up'    { if ($Kibana) { docker @all up -d --wait --wait-timeout 120 } else { docker @compose up -d --wait --wait-timeout 120 } }
    'down'  { docker @all down }
    'reset' { docker @all down --volumes --remove-orphans }
    'logs'  { if ($Service) { docker @all logs -f --tail=100 $Service } else { docker @all logs -f --tail=100 } }
}
exit $LASTEXITCODE
