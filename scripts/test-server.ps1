#requires -Version 7.0
param([ValidateRange(1, 65535)][int]$Port = 8080)

$ErrorActionPreference = 'Stop'
$endpoint = "127.0.0.1:$Port"
$base = "http://$endpoint"
$resources = Join-Path $PSScriptRoot '../src/main/resources'
$script:passed = 0

function Assert-Check([bool]$Condition, [string]$Label) {
    if (-not $Condition) { throw "Failed check: $Label" }
    $script:passed++
    Write-Host "PASS $Label"
}

function Test-Response([string]$Path, [int]$Expected, [string]$Method = 'GET',
                       [string]$Body, [string]$MediaType) {
    $options = @{ Uri = "$base$Path"; Method = $Method; SkipHttpErrorCheck = $true; TimeoutSec = 8 }
    if ($Body) { $options.Body = $Body }
    if ($MediaType) { $options.ContentType = $MediaType }
    $result = Invoke-WebRequest @options
    Assert-Check ($result.StatusCode -eq $Expected) "$Method $Path $MediaType -> $Expected"
    return $result
}

function Test-RequestLine([string]$Path, [string]$Authority, [int]$Expected) {
    # Preserve the exact target and header on the wire, without URI normalization.
    $tcp = [Net.Sockets.TcpClient]::new('127.0.0.1', $Port)
    try {
        $tcp.ReceiveTimeout = 5000
        $stream = $tcp.GetStream()
        $request = "GET $Path HTTP/1.1`r`nHost: $Authority`r`nConnection: close`r`n`r`n"
        $bytes = [Text.Encoding]::ASCII.GetBytes($request)
        $stream.Write($bytes, 0, $bytes.Length)
        $line = [IO.StreamReader]::new($stream).ReadLine()
        Assert-Check ($line -like "HTTP/1.1 $Expected *") "$Path ($Authority) -> $Expected"
    } finally { $tcp.Dispose() }
}

$homePage = Test-Response '/' 200
Assert-Check ($homePage.Headers['Content-Type'][0] -like 'text/html*') 'HTML content type'
foreach ($header in 'Server', 'Date', 'Content-Length') {
    Assert-Check ($homePage.Headers.ContainsKey($header)) "Response includes $header"
}
foreach ($path in '/index.html', '/contact.html', '/about.html', '/test.html') {
    $null = Test-Response $path 200
}

$client = [Net.Http.HttpClient]::new()
$client.Timeout = [TimeSpan]::FromSeconds(8)
try {
    foreach ($file in 'sample1.txt', 'sample2.txt', 'photo.jpg') {
        $response = $client.GetAsync("$base/$file").GetAwaiter().GetResult()
        $bytes = $response.Content.ReadAsByteArrayAsync().GetAwaiter().GetResult()
        $original = [IO.File]::ReadAllBytes((Join-Path $resources $file))
        Assert-Check ($response.StatusCode -eq 200) "GET $file"
        Assert-Check ($response.Content.Headers.ContentType.MediaType -eq 'application/octet-stream') "$file type"
        Assert-Check ($response.Content.Headers.ContentDisposition.DispositionType -eq 'attachment') "$file disposition"
        Assert-Check ([Collections.StructuralComparisons]::StructuralEqualityComparer.Equals($bytes, $original)) "$file bytes"
        $response.Dispose()
    }

    $null = Test-Response '/upload' 201 POST '{"name":"demo"}' 'application/json'
    $null = Test-Response '/upload' 400 POST '{' 'application/json'
    $null = Test-Response '/upload' 400 POST '' 'application/json'
    $null = Test-Response '/upload' 415 POST 'example' 'text/plain'
    $null = Test-Response '/upload' 415 POST
    $null = Test-Response '/missing.html' 404
    $null = Test-Response '/unsupported.pdf' 415
    foreach ($method in 'PUT', 'DELETE', 'PATCH') {
        $null = Test-Response '/' 405 $method
    }
    foreach ($path in '/../missing.txt', '/deep/../../missing.txt', '//missing.txt') {
        Test-RequestLine $path $endpoint 403
    }
    Test-RequestLine '/' 'example.invalid' 403

    foreach ($mode in 'keep-alive', 'close') {
        $req = [Net.Http.HttpRequestMessage]::new([Net.Http.HttpMethod]::Get, "$base/")
        $req.Headers.Connection.Add($mode)
        $reply = $client.SendAsync($req).GetAwaiter().GetResult()
        Assert-Check ($reply.Headers.Connection.Contains($mode)) "Connection $mode"
        $reply.Dispose()
        $req.Dispose()
    }
    $gets = 1..5 | ForEach-Object { $client.GetAsync("$base/") }
    $posts = 1..3 | ForEach-Object {
        $content = [Net.Http.StringContent]::new('{"batch":true}', [Text.Encoding]::UTF8, 'application/json')
        $client.PostAsync("$base/upload", $content)
    }
    foreach ($task in $gets) {
        Assert-Check ($task.GetAwaiter().GetResult().StatusCode -eq 200) 'Concurrent GET'
    }
    foreach ($task in $posts) {
        Assert-Check ($task.GetAwaiter().GetResult().StatusCode -eq 201) 'Concurrent POST'
    }
} finally { $client.Dispose() }
Write-Host "$script:passed checks passed"
