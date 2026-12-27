#Requires -Version 7.0
param(
    [string]$DockerPath = 'docker',
    [ValidateRange(1024, 65535)][int]$Port = 18088,
    [ValidateRange(1024, 65535)][int]$RestorePort = 18089,
    [string]$BackupDirectory = (Join-Path $PSScriptRoot '../backups')
)

$ErrorActionPreference = 'Stop'
$PSNativeCommandUseErrorActionPreference = $false
if ($Port -eq $RestorePort) { throw '请为验收和恢复使用不同端口' }

function Assert-Check($Condition, [string]$Message) {
    if (!$Condition) { throw $Message }
}

function Invoke-Compose([string]$Name, [string[]]$Arguments) {
    & $DockerPath compose --env-file $envFile --project-name $Name @Arguments
    if ($LASTEXITCODE -ne 0) { throw "Compose 操作失败：$Name $($Arguments[0])" }
}

function Invoke-Market([string]$Base, [string]$Path, [string]$Method = 'GET',
                       $Payload = $null, [string]$Authorization, [string]$Photo) {
    $request = @{ Uri = $Base + $Path; Method = $Method; TimeoutSec = 15 }
    if ($Authorization) { $request.Headers = @{ Authorization = $Authorization } }
    if ($Photo) { $request.Form = @{ file = Get-Item -LiteralPath $Photo } }
    elseif ($null -ne $Payload) {
        $request.ContentType = 'application/json; charset=utf-8'
        $request.Body = ConvertTo-Json -Depth 8 -InputObject $Payload
    }
    $result = Invoke-RestMethod @request
    Assert-Check ($result.code -eq 0) "接口未返回成功：$Path"
    return $result.data
}

function Wait-Market([string]$Base) {
    for ($i = 0; $i -lt 24; $i++) {
        try {
            $config = Invoke-Market $Base '/api/auth/config'
            if ($config.accessCodeRequired -eq $true) { return }
        } catch { }
        Start-Sleep -Seconds 2
    }
    throw "试用环境未就绪：$Base"
}

function Test-Image([string]$Base, [string]$Path) {
    $response = Invoke-WebRequest "$Base$Path" -TimeoutSec 15
    Assert-Check ($response.Headers['Content-Type'] -contains 'image/png') '商品照片未通过代理正确返回'
    return [Convert]::ToHexString([Security.Cryptography.SHA256]::HashData($response.Content))
}

function Test-State([string]$Base, $Recorded) {
    $order = Invoke-Market $Base "/api/orders/$($Recorded.OrderId)" -Authorization $Recorded.Buyer
    Assert-Check ($order.status -eq 'COMPLETED' -and $order.confirmedPickupLocation -eq $Recorded.Place) '订单或确认的交接地点丢失'
    $thread = Invoke-Market $Base "/api/conversations/$($Recorded.ChatId)/messages" -Authorization $Recorded.Seller
    Assert-Check ($thread.messages.content -contains $Recorded.ChatMessage) '商品会话丢失'
    $ticket = Invoke-Market $Base "/api/staff/tickets/$($Recorded.TicketId)" -Authorization $Recorded.Staff
    Assert-Check ($ticket.ticket.status -eq 'RESOLVED' -and $ticket.messages.content -contains $Recorded.Reply) '客服结单或回复丢失'
    Assert-Check ((Test-Image $Base $Recorded.Image) -eq $Recorded.ImageHash) '商品照片内容不一致'
}

$docker = Get-Command $DockerPath -ErrorAction Stop
$DockerPath = $docker.Source
$originalPath = $env:Path
if ($IsWindows) { $env:Path = (Split-Path -Parent $DockerPath) + [IO.Path]::PathSeparator + $env:Path }
& $DockerPath info --format '{{.ServerVersion}}'
if ($LASTEXITCODE -ne 0) { throw 'Docker 引擎未就绪' }

$suffix = [Guid]::NewGuid().ToString('N').Substring(0, 10)
$sourceName = "campus-check-$suffix"
$restoreName = "$sourceName-restore"
$scratch = New-Item -ItemType Directory -Path (Join-Path ([IO.Path]::GetTempPath()) $sourceName)
$envFile = Join-Path $scratch.FullName '.env'
$rosterFile = Join-Path $scratch.FullName 'roster.json'
$invitationFile = Join-Path $scratch.FullName 'invitations.csv'
$localOrigin = "http://127.0.0.1:$Port"
$restoreOrigin = "http://127.0.0.1:$RestorePort"
$jwt = [Convert]::ToHexString([Security.Cryptography.RandomNumberGenerator]::GetBytes(32))
$password = [Convert]::ToHexString([Security.Cryptography.RandomNumberGenerator]::GetBytes(24))
$staff = 'Basic ' + [Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes("support:$password"))
$started = [System.Collections.Generic.List[string]]::new()
$environment = @{
    JWT_SECRET = $jwt; APP_STAFF_USERNAME = 'support'; APP_STAFF_PASSWORD = $password
    MARKET_BIND = '127.0.0.1'; MARKET_PORT = [string]$Port; APP_WEB_ORIGIN = ''
    MARKET_ROSTER_FILE = $rosterFile.Replace('\', '/')
}
$previous = @{}
$archive = $null
Push-Location (Join-Path $PSScriptRoot '..')
try {
    foreach ($key in $environment.Keys) {
        $previous[$key] = [Environment]::GetEnvironmentVariable($key)
        [Environment]::SetEnvironmentVariable($key, $environment[$key])
    }
    New-Item -ItemType File -Path $envFile | Out-Null
    & "$PSScriptRoot/new-invitations.ps1" -Participants "$PSScriptRoot/roster.example.csv" -OutputDirectory $scratch.FullName
    $participants = @(Import-Csv -LiteralPath $invitationFile)
    $started.Add($sourceName)
    Invoke-Compose $sourceName @('up','-d','--build')
    Wait-Market $localOrigin

    $page = Invoke-WebRequest $localOrigin -TimeoutSec 15
    $bundle = Invoke-WebRequest "$localOrigin/assets/app.js" -TimeoutSec 15
    Assert-Check ($page.Content -match 'id="app"' -and $bundle.Content.Length -gt 1000) '前端入口或构建资源无法访问'
    $accounts = foreach ($participant in $participants) {
        $form = @{
            school = $participant.school; campus = $participant.campus
            name = $participant.name; studentId = $participant.studentId
        }
        $denied = Invoke-WebRequest "$localOrigin/api/auth/login" -Method Post -TimeoutSec 15 -ContentType 'application/json; charset=utf-8' -Body (ConvertTo-Json $form) -SkipHttpErrorCheck
        Assert-Check ($denied.StatusCode -eq 403) '试用环境未拒绝缺少访问码的登录'
        $form.accessCode = $participant.accessCode
        $account = Invoke-Market $localOrigin '/api/auth/login' 'POST' $form
        Assert-Check (![string]::IsNullOrWhiteSpace($account.token)) '访问码登录未签发会话'
        'Bearer ' + $account.token
    }
    $buyer = $accounts[0]
    $seller = $accounts[1]
    $staffDenied = Invoke-WebRequest "$localOrigin/api/staff/me" -Headers @{Authorization=$buyer} -SkipHttpErrorCheck -TimeoutSec 15
    Assert-Check ($staffDenied.StatusCode -eq 401) '学生会话不应能访问客服工作台'
    Write-Host '通过：网页资源、试用访问码、客服账号隔离'

    $category = Invoke-Market $localOrigin '/api/categories' | Where-Object name -eq '书籍教材' | Select-Object -First 1
    Assert-Check ($null -ne $category.id) '缺少书籍教材分类'
    $photoPath = Join-Path (Get-Location).Path '校园闲置后端/java333/database/demo-images/book.png'
    $upload = Invoke-Market $localOrigin '/api/uploads' 'POST' -Authorization $seller -Photo $photoPath
    Assert-Check ($upload.url -match '^/uploads/[0-9a-f-]+\.png$') '上传未返回站内图片地址'
    $place = '验收用图书馆南门'
    $product = Invoke-Market $localOrigin '/api/products' 'POST' @{
        categoryId = $category.id; title = '验收用教材'; description = '独立环境的合成测试商品'
        price = 8; stock = 1; conditionLevel = '9成新'; tradeLocation = $place; imageUrls = @($upload.url)
    } $seller
    $imageHash = Test-Image $localOrigin $upload.url
    $chat = Invoke-Market $localOrigin '/api/conversations' 'POST' @{kind='MERCHANT';productId=$product.id} $buyer
    $chatMessage = '验收消息：请问可在图书馆面交吗？'
    $null = Invoke-Market $localOrigin "/api/conversations/$($chat.id)/messages" 'POST' @{content=$chatMessage} $buyer
    $null = Invoke-Market $localOrigin "/api/conversations/$($chat.id)/messages" 'POST' @{content='验收回复：可以。'} $seller
    $cart = Invoke-Market $localOrigin '/api/cart' 'POST' @{productId=$product.id;quantity=1} $buyer
    $order = @(Invoke-Market $localOrigin '/api/orders' 'POST' @{cartItemIds=@($cart.id)} $buyer)[0]
    Assert-Check ($order.status -eq 'READY_FOR_PICKUP') '订单未进入待取货状态'
    $proposedAt = [DateTime]::UtcNow.AddHours(9).ToString("yyyy-MM-dd'T'HH:mm:ss")
    $appointmentPath = "/api/conversations/$($chat.id)/appointments"
    $proposal = Invoke-Market $localOrigin $appointmentPath 'POST' @{orderId=$order.id;location=$place;proposedAt=$proposedAt} $buyer
    $appointment = $proposal.messages | Where-Object action -eq 'APPOINTMENT' | Select-Object -Last 1
    $null = Invoke-Market $localOrigin "$appointmentPath/$($appointment.appointmentId)" 'POST' @{status='CONFIRMED'} $seller
    $confirmedOrder = Invoke-Market $localOrigin "/api/orders/$($order.id)" -Authorization $buyer
    Assert-Check ($confirmedOrder.confirmedPickupLocation -eq $place -and $confirmedOrder.pickupTime) '确认的面交信息未同步到订单'
    $completed = Invoke-Market $localOrigin "/api/orders/$($order.id)/complete" 'POST' -Authorization $buyer
    Assert-Check ($completed.status -eq 'COMPLETED') '验收订单未完成'
    Write-Host '通过：上传照片、发商品、站内沟通、下单、面交、确认取货'

    $support = Invoke-Market $localOrigin '/api/conversations' 'POST' @{kind='SUPPORT'} $buyer
    $ticketThread = Invoke-Market $localOrigin "/api/conversations/$($support.id)/tickets" 'POST' @{reason='验收工单：请求说明面交地点。'} $buyer
    $ticketId = $ticketThread.ticket.id
    $ticketPath = "/api/staff/tickets/$ticketId"
    $null = Invoke-Market $localOrigin "$ticketPath/start" 'POST' -Authorization $staff
    $null = Invoke-Market $localOrigin "$ticketPath/reply" 'POST' @{text='验收人工回复：请查看订单详情。'} $staff
    $reply = '验收结单：已核对面交地点。'
    $null = Invoke-Market $localOrigin "$ticketPath/resolve" 'POST' @{text=$reply} $staff
    $studentView = Invoke-Market $localOrigin "/api/conversations/$($support.id)/messages" -Authorization $buyer
    Assert-Check ($studentView.ticket.status -eq 'RESOLVED' -and $studentView.messages.content -contains $reply) '学生端未看到结单结果'
    Write-Host '通过：提交工单、受理、人工回复、结单回执'

    $record = @{
        Buyer=$buyer; Seller=$seller; Staff=$staff; OrderId=$order.id; ChatId=$chat.id
        ChatMessage=$chatMessage; TicketId=$ticketId; Reply=$reply; Place=$place
        Image=$upload.url; ImageHash=$imageHash
    }
    Invoke-Compose $sourceName @('restart','backend')
    Wait-Market $localOrigin
    Test-State $localOrigin $record
    Write-Host '通过：后端重启后，订单、消息、工单和图片仍可读'

    $backup = & "$PSScriptRoot/backup.ps1" -Destination $BackupDirectory -DockerPath $DockerPath -ProjectName $sourceName -EnvironmentFile $envFile
    $archive = $backup.Path
    Assert-Check ($archive -and (Get-FileHash -LiteralPath $archive -Algorithm SHA256).Hash -eq $backup.Hash) '备份校验值不匹配'
    Wait-Market $localOrigin

    [Environment]::SetEnvironmentVariable('MARKET_PORT', [string]$RestorePort)
    $started.Add($restoreName)
    foreach ($service in @('backend','web')) {
        & $DockerPath image tag "$sourceName-${service}" "$restoreName-${service}"
        if ($LASTEXITCODE -ne 0) { throw "无法复用 $service 镜像用于恢复验证" }
    }
    $snapshot = Split-Path -Parent $archive
    Invoke-Compose $restoreName @('run','--rm','--no-deps','--user','0','--volume',
        "${snapshot}:/backup:ro",'--entrypoint','/bin/sh','backend','-ec',
        'test -z "$(ls -A /var/lib/campus)" && tar -xzf /backup/campus-data.tar.gz -C /var/lib/campus && chown -R 10001:10001 /var/lib/campus')
    Invoke-Compose $restoreName @('up','-d','--no-build')
    Wait-Market $restoreOrigin
    Test-State $restoreOrigin $record
    Write-Host '通过：从备份恢复到独立数据卷，订单、消息、工单和照片均一致'
    Write-Host "验收归档：$archive"
} finally {
    try {
        foreach ($project in $started) {
            try { Invoke-Compose $project @('down','--volumes','--remove-orphans','--rmi','local') }
            catch { Write-Warning "请清理本次隔离项目 $project" }
        }
    } finally {
        foreach ($key in $previous.Keys) { [Environment]::SetEnvironmentVariable($key, $previous[$key]) }
        $env:Path = $originalPath
        Pop-Location
        foreach ($file in @($envFile,$rosterFile,$invitationFile)) {
            if (Test-Path -LiteralPath $file) { Remove-Item -LiteralPath $file }
        }
    }
}
