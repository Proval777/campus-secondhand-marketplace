#Requires -Version 7.0
param(
    [string]$ApiBase = 'http://localhost:8080',
    [string]$School = '安徽信息工程学院',
    [string]$Campus = '新芜校区',
    [string]$TargetStudentId,
    [string]$TargetName
)

$ErrorActionPreference = 'Stop'
$ApiBase = $ApiBase.TrimEnd('/')
if ($TargetStudentId -and !$TargetName) { throw '指定账号时请同时提供 -TargetName，保留账号当前姓名。' }

function Invoke-MarketRequest {
    param([string]$Method, [string]$Path, [hashtable]$Headers = @{}, $Body)
    $parameters = @{ Method = $Method; Uri = $ApiBase + $Path; Headers = $Headers }
    if ($null -ne $Body) {
        $parameters.ContentType = 'application/json; charset=utf-8'
        $parameters.Body = ConvertTo-Json $Body -Depth 8
    }
    $response = Invoke-RestMethod @parameters
    if ($response.code -ne 0) { throw $response.message }
    return $response.data
}

function Get-DemoHeaders {
    param([string]$StudentId, [string]$Name)
    $account = Invoke-MarketRequest -Method POST -Path '/api/auth/login' -Body @{
        school = $School; campus = $Campus; name = $Name; studentId = $StudentId
    }
    return @{ Authorization = 'Bearer ' + $account.token }
}

$categories = @(Invoke-MarketRequest -Method GET -Path '/api/categories')
$createdIds = [System.Collections.Generic.HashSet[long]]::new()
$created = 0
$skipped = 0

function Ensure-DemoProduct {
    param($Fixture, [hashtable]$Headers)
    $title = $Fixture.title + '（示例）'
    $existing = @(Invoke-MarketRequest -Method GET -Path '/api/inventory' -Headers $Headers)
    $product = $existing | Where-Object { $_.title -eq $title -and $_.campus -eq $Campus } | Select-Object -First 1
    if ($product) {
        $script:skipped++
        Write-Host "已存在 $title"
        return $product
    }
    $category = $categories | Where-Object name -eq $Fixture.category | Select-Object -First 1
    if (!$category) { throw "找不到分类 $($Fixture.category)" }
    $photo = Get-Item -LiteralPath (Join-Path $PSScriptRoot ('demo-images/' + $Fixture.image + '.png'))
    $upload = Invoke-RestMethod -Method POST -Uri ($ApiBase + '/api/uploads') -Headers $Headers -Form @{ file = $photo }
    if ($upload.code -ne 0) { throw $upload.message }
    $product = Invoke-MarketRequest -Method POST -Path '/api/products' -Headers $Headers -Body @{
        categoryId = $category.id
        title = $title
        description = '【示例商品】用于平台功能体验。图片仅作展示，不代表真实卖家的实物。' + $Fixture.description
        price = $Fixture.price; originalPrice = $Fixture.originalPrice
        conditionLevel = $Fixture.condition
        campus = $Campus; tradeLocation = $Fixture.place
        stock = $Fixture.stock; imageUrls = @($upload.data.url)
    }
    $null = $createdIds.Add([long]$product.id)
    $script:created++
    Write-Host "已导入 $title"
    return $product
}

function Ensure-DemoOrder {
    param([hashtable]$BuyerHeaders, $Product, [string]$Marker, [string]$State = 'ready')
    $orders = @(Invoke-MarketRequest -Method GET -Path '/api/orders?role=buyer' -Headers $BuyerHeaders)
    $order = $orders | Where-Object buyerRemark -eq $Marker | Select-Object -First 1
    if (!$order) {
        $cart = @(Invoke-MarketRequest -Method GET -Path '/api/cart' -Headers $BuyerHeaders)
        $item = $cart | Where-Object productId -eq $Product.id | Select-Object -First 1
        if ($item) {
            $item = Invoke-MarketRequest -Method PUT -Path ("/api/cart/" + $item.id) -Headers $BuyerHeaders -Body @{ quantity = 1 }
        } else {
            $item = Invoke-MarketRequest -Method POST -Path '/api/cart' -Headers $BuyerHeaders -Body @{ productId = $Product.id; quantity = 1 }
        }
        $createdOrders = @(Invoke-MarketRequest -Method POST -Path '/api/orders' -Headers $BuyerHeaders -Body @{
            cartItemIds = @($item.id); buyerRemark = $Marker
        })
        $order = $createdOrders[0]
    }
    if ($State -in @('done', 'refund') -and $order.status -eq 'READY_FOR_PICKUP') {
        $order = Invoke-MarketRequest -Method POST -Path ("/api/orders/" + $order.id + '/complete') -Headers $BuyerHeaders
    }
    if ($State -eq 'refund' -and $order.status -eq 'COMPLETED') {
        $order = Invoke-MarketRequest -Method POST -Path ("/api/orders/" + $order.id + '/refund') -Headers $BuyerHeaders -Body @{
            reason = '【示例售后】商品外观与描述有差异，申请协商退货。'
        }
    }
    Write-Host ("示例订单 " + $order.id + '：' + $order.status)
    return $order
}

$targetHeaders = if ($TargetStudentId) { Get-DemoHeaders -StudentId $TargetStudentId -Name $TargetName } else { $null }
$fixtures = Get-Content -Raw -Encoding utf8 (Join-Path $PSScriptRoot 'demo-products.json') | ConvertFrom-Json
$products = @{}
for ($index = 0; $index -lt $fixtures.Count; $index++) {
    $fixture = $fixtures[$index]
    $headers = if ($fixture.owner -eq 'current' -and $targetHeaders) {
        $targetHeaders
    } else {
        Get-DemoHeaders -StudentId ([string](99010001 + $index)) -Name ($fixture.seller + '（示例）')
    }
    $products[$fixture.title] = Ensure-DemoProduct -Fixture $fixture -Headers $headers
}

if ($targetHeaders) {
    # Add private inventory examples without increasing the public catalogue.
    $privateFixtures = @(
        @{ title='闲置小书架·已下架'; category='生活用品'; price=29; originalPrice=69; condition='9成新'; image='desk'; place='宿舍楼'; stock=1; description='个人下架商品示例。'; state='OFF_SHELF' },
        @{ title='备用双肩包·已下架'; category='服饰鞋包'; price=39; originalPrice=109; condition='9成新'; image='bag'; place='图书馆'; stock=1; description='个人下架商品示例。'; state='OFF_SHELF' },
        @{ title='旧款电子表·已售罄'; category='服饰鞋包'; price=35; originalPrice=89; condition='9成新'; image='watch'; place='生活区'; stock=1; description='个人已售商品示例。'; state='SOLD' },
        @{ title='闲置胶片相机·已售罄'; category='数码电子'; price=199; originalPrice=499; condition='功能正常'; image='camera'; place='校门口'; stock=1; description='个人已售商品示例。'; state='SOLD' }
    )
    $demoBuyer = Get-DemoHeaders -StudentId '99019999' -Name '体验买家（示例）'
    foreach ($fixture in $privateFixtures) {
        $product = Ensure-DemoProduct -Fixture $fixture -Headers $targetHeaders
        if ($fixture.state -eq 'OFF_SHELF' -and $createdIds.Contains([long]$product.id)) {
            $null = Invoke-MarketRequest -Method PUT -Path ("/api/products/" + $product.id + '/status') -Headers $targetHeaders -Body @{status='OFF_SHELF'}
        }
        if ($fixture.state -eq 'SOLD') {
            $null = Ensure-DemoOrder -BuyerHeaders $demoBuyer -Product $product -Marker ('【示例订单】售出 ' + $fixture.title + ' / ' + $TargetStudentId) -State 'done'
        }
    }

    $null = Ensure-DemoOrder -BuyerHeaders $targetHeaders -Product $products['考研英语复习资料'] -Marker '【示例订单】个人买入·待取货' -State 'ready'
    $null = Ensure-DemoOrder -BuyerHeaders $targetHeaders -Product $products['篮球'] -Marker '【示例订单】个人买入·交易完成' -State 'done'
    $null = Ensure-DemoOrder -BuyerHeaders $targetHeaders -Product $products['球拍套装'] -Marker '【示例订单】个人买入·售后处理' -State 'refund'
    $null = Ensure-DemoOrder -BuyerHeaders $demoBuyer -Product $products['机械键盘'] -Marker ('【示例订单】个人卖出·待取货 / ' + $TargetStudentId) -State 'ready'

    $mine = @(Invoke-MarketRequest -Method GET -Path '/api/inventory' -Headers $targetHeaders)
    $bought = @(Invoke-MarketRequest -Method GET -Path '/api/orders?role=buyer' -Headers $targetHeaders)
    $sold = @(Invoke-MarketRequest -Method GET -Path '/api/orders?role=seller' -Headers $targetHeaders)
    Write-Host "个人闲置 $($mine.Count) 件，买入订单 $($bought.Count) 笔，卖出订单 $($sold.Count) 笔。"
}
Write-Output "完成：新增 $created 件，已存在 $skipped 件。"
