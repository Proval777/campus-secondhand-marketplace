#Requires -Version 7.0
param(
    [string]$Destination = (Join-Path $PSScriptRoot '../backups'),
    [string]$DockerPath = 'docker',
    [string]$ProjectName,
    [string]$EnvironmentFile
)

$ErrorActionPreference = 'Stop'
$PSNativeCommandUseErrorActionPreference = $false
$compose = @('compose')
if ($ProjectName) { $compose += @('--project-name', $ProjectName) }
if ($EnvironmentFile) { $compose += @('--env-file', (Resolve-Path -LiteralPath $EnvironmentFile).Path) }
$backupRoot = New-Item -ItemType Directory -Path $Destination -Force
$stamp = Get-Date -Format 'yyyyMMdd-HHmmss-fff'
$snapshot = New-Item -ItemType Directory -Path (Join-Path $backupRoot.FullName $stamp)
$archive = Join-Path $snapshot.FullName 'campus-data.tar.gz'

Push-Location (Join-Path $PSScriptRoot '..')
try {
    $running = & $DockerPath @compose ps --status running --quiet backend
    if ($LASTEXITCODE -ne 0 -or !$running) { throw '后端未运行，无法备份当前项目' }

    & $DockerPath @compose stop backend | Out-Host
    if ($LASTEXITCODE -ne 0) { throw '无法停止后端，备份已中止' }
    try {
        & $DockerPath @compose run --rm --no-deps --user 0 --volume "$($snapshot.FullName):/backup" --entrypoint /bin/sh backend -ec 'test -s /var/lib/campus/campus-market.mv.db && tar -czf /backup/campus-data.tar.gz -C /var/lib/campus . && tar -tzf /backup/campus-data.tar.gz >/dev/null' | Out-Host
        if ($LASTEXITCODE -ne 0 -or !(Test-Path -LiteralPath $archive)) { throw '备份未通过校验' }
        $digest = Get-FileHash -LiteralPath $archive -Algorithm SHA256
    } finally {
        & $DockerPath @compose start backend | Out-Host
        if ($LASTEXITCODE -ne 0) { throw '备份后启动后端失败，请执行 docker compose start backend 恢复服务' }
    }
    $digest
} finally {
    Pop-Location
}
