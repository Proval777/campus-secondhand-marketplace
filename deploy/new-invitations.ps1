#Requires -Version 7.0
param(
    [Parameter(Mandatory)][string]$Participants,
    [string]$OutputDirectory = (Join-Path $PSScriptRoot 'private')
)

$ErrorActionPreference = 'Stop'
$rows = @(Import-Csv -LiteralPath $Participants -Encoding utf8)
if (!$rows.Count) { throw '名单为空' }
$keys = [System.Collections.Generic.HashSet[string]]::new([StringComparer]::Ordinal)
$roster = [System.Collections.Generic.List[object]]::new()
$delivery = [System.Collections.Generic.List[object]]::new()

foreach ($row in $rows) {
    $school = ([string]$row.school).Trim()
    $campus = ([string]$row.campus).Trim()
    $name = ([string]$row.name).Trim()
    $studentId = ([string]$row.studentId).Trim()
    if (!$school -or $school.Length -gt 100 -or !$campus -or $campus.Length -gt 100 -or
        !$name -or $name.Length -gt 40 -or $studentId -cnotmatch '^[0-9]{6,20}$') {
        throw '检查 school、campus、name 和 6 至 20 位数字 studentId'
    }
    if (!$keys.Add($school + ':' + $studentId)) { throw '同一学校的学号不能重复' }

    $accessCode = [Convert]::ToHexString([Security.Cryptography.RandomNumberGenerator]::GetBytes(24)).ToLowerInvariant()
    $digest = [Security.Cryptography.SHA256]::HashData([Text.Encoding]::UTF8.GetBytes($accessCode))
    $roster.Add([ordered]@{
        school = $school; campus = $campus; name = $name; studentId = $studentId
        codeSha256 = [Convert]::ToHexString($digest).ToLowerInvariant()
    })
    $delivery.Add([pscustomobject][ordered]@{
        school = $school; campus = $campus; name = $name; studentId = $studentId; accessCode = $accessCode
    })
}

$directory = New-Item -ItemType Directory -Path $OutputDirectory -Force
$rosterFile = Join-Path $directory.FullName 'roster.json'
$deliveryFile = Join-Path $directory.FullName 'invitations.csv'
if ((Test-Path -LiteralPath $rosterFile) -or (Test-Path -LiteralPath $deliveryFile)) {
    throw '目标文件已经存在。请选择新的输出文件夹，以免覆盖当前访问码。'
}
$delivery | Export-Csv -LiteralPath $deliveryFile -NoClobber -Encoding utf8BOM
$json = ConvertTo-Json -InputObject $roster.ToArray() -Depth 3
New-Item -ItemType File -Path $rosterFile -Value $json | Out-Null
Write-Host "已生成 $($roster.Count) 份试用访问码。roster.json 用于部署，invitations.csv 仅供管理员逐人发放。"
