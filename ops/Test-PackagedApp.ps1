[CmdletBinding()]
param([switch]$Production, [switch]$Capacity, [ValidateRange(4,100000)][int]$Requests = 200,
    [ValidateRange(1,128)][int]$Concurrency = 8)

$ErrorActionPreference = 'Stop'
if ($Capacity -and !$Production) { throw 'Capacity checks require -Production for file-backed storage.' }
Add-Type -AssemblyName System.Net.Http
$artifacts = @(Get-ChildItem -LiteralPath (Join-Path $PSScriptRoot '../target') -Filter '*.jar' -File)
if ($artifacts.Count -ne 1) { throw 'Expected one application JAR. Run mvn clean verify first.' }

$work = New-Item -ItemType Directory -Path (Join-Path ([IO.Path]::GetTempPath()) ([guid]::NewGuid().ToString('N')))
$logPath = Join-Path $work.FullName 'startup.log'
$errorPath = Join-Path $work.FullName 'startup.err'
$handler = [Net.Http.HttpClientHandler]::new()
$handler.AllowAutoRedirect = $false
$client = [Net.Http.HttpClient]::new($handler)
$client.Timeout = [TimeSpan]::FromSeconds(10)
$app = $null
$priorJwt = $env:JWT_SECRET
try {
    $randomBytes = New-Object byte[] 32
    [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($randomBytes)
    $env:JWT_SECRET = [Convert]::ToBase64String($randomBytes)
    $arguments = @('-jar', ('"{0}"' -f $artifacts[0].FullName), '--server.address=127.0.0.1',
        '--server.port=0', '--spring.datasource.url=jdbc:h2:mem:packagecheck',
        '--logging.level.org.springframework.boot.web.embedded.tomcat.TomcatWebServer=INFO')
    $java = Join-Path $env:JAVA_HOME 'bin/java.exe'
    if ($Production) {
        $listener = [Net.Sockets.TcpListener]::new([Net.IPAddress]::Loopback, 0)
        $listener.Start()
        try { $managementPort = $listener.LocalEndpoint.Port } finally { $listener.Stop() }
        $arguments += @('--spring.profiles.active=prod', '--app.base-url=https://short.example',
            '--app.moderation-token=local-package-check-0000000000000000',
            '--spring.datasource.password=local-package-check', "--management.server.port=$managementPort")
        $arguments = @($arguments | Where-Object { $_ -ne '--spring.datasource.url=jdbc:h2:mem:packagecheck' })
        $arguments += '--spring.datasource.url=jdbc:h2:file:./packagecheck'
        $probe = Start-Process $java -ArgumentList ($arguments + '--LINK_DATABASE_MUST_EXIST=true') -WorkingDirectory $work.FullName -WindowStyle Hidden -PassThru -RedirectStandardOutput $logPath -RedirectStandardError $errorPath
        try {
            if (!$probe.WaitForExit(60000)) { throw 'Missing database did not stop production startup.' }
            if ($probe.ExitCode -eq 0 -or (Test-Path (Join-Path $work.FullName 'packagecheck.mv.db')) -or
                !(Select-String -LiteralPath $logPath,$errorPath -SimpleMatch 'IFEXISTS=true')) {
                throw 'Expected startup to fail specifically because the database does not exist.'
            }
        } finally {
            if (!$probe.HasExited) { $probe.Kill(); $probe.WaitForExit() }
            $probe.Dispose()
        }
        $arguments += '--LINK_DATABASE_MUST_EXIST=false'
    }
    $app = Start-Process $java -ArgumentList $arguments -WorkingDirectory $work.FullName -WindowStyle Hidden -PassThru -RedirectStandardOutput $logPath -RedirectStandardError $errorPath
    $deadline = [DateTime]::UtcNow.AddSeconds(90)
    do {
        if ($app.HasExited) { throw "Application exited with code $($app.ExitCode)." }
        $started = Select-String -LiteralPath $logPath -Pattern 'Tomcat started on port (\d+)' | Select-Object -First 1
        if ($started -and (!$Production -or (Select-String -LiteralPath $logPath -Pattern "Tomcat started on port $managementPort "))) { break }
        Start-Sleep -Milliseconds 250
    } while ([DateTime]::UtcNow -lt $deadline)
    if (!$started) { throw 'Timed out waiting for Tomcat.' }
    $base = 'http://127.0.0.1:' + $started.Matches[0].Groups[1].Value
    $admin = if ($Production) { "http://127.0.0.1:$managementPort" } else { $base }
    $health = $client.GetStringAsync("$admin/actuator/health").Result | ConvertFrom-Json
    if ($health.status -ne 'UP') { throw 'Application health check failed.' }
    if (!$client.GetStringAsync("$base/").Result.Contains('Shorten a link') -or
        !$client.GetAsync("$base/site/links.js").Result.IsSuccessStatusCode) { throw 'Public forms unavailable.' }
    $destination = 'https://example.org/package-check'
    $body = [Net.Http.StringContent]::new((@{originalUrl=$destination} | ConvertTo-Json), [Text.Encoding]::UTF8, 'application/json')
    $created = $client.PostAsync("$base/api/v1/urls", $body).Result
    if ([int]$created.StatusCode -ne 201) { throw "Create returned $($created.StatusCode)." }
    $link = $created.Content.ReadAsStringAsync().Result | ConvertFrom-Json
    $path = ([uri]$link.shortUrl).AbsolutePath
    $redirect = $client.GetAsync("$base$path").Result
    if ([int]$redirect.StatusCode -ne 302 -or $redirect.Headers.Location.AbsoluteUri -ne $destination) { throw 'Unexpected redirect.' }
    $details = $client.GetStringAsync("$base/api/v1/urls$path").Result | ConvertFrom-Json
    if ($details.clickCount -ne 1) { throw 'Expected one recorded click.' }
    # Exercise the bearer-only analytics journey on the disposable instance.
    function Post-Json($route, $payload) {
        $content = [Net.Http.StringContent]::new(($payload | ConvertTo-Json), [Text.Encoding]::UTF8, 'application/json')
        try {
            $result = $client.PostAsync("$base/api/v1/$route", $content).Result
            try {
                if (!$result.IsSuccessStatusCode) { throw "POST $route returned $([int]$result.StatusCode)." }
                return ($result.Content.ReadAsStringAsync().Result | ConvertFrom-Json)
            } finally { $result.Dispose() }
        } finally { $content.Dispose() }
    }
    $account = @{email='package@example.org'; password=[guid]::NewGuid().ToString(); displayName='Package check'}
    $client.DefaultRequestHeaders.Add('X-CSRF-Guard','1')
    $null = Post-Json 'auth/register' $account
    $access = Post-Json 'auth/login' @{email=$account.email;password=$account.password}
    $null = $client.DefaultRequestHeaders.Remove('X-CSRF-Guard')
    $client.DefaultRequestHeaders.Authorization = [Net.Http.Headers.AuthenticationHeaderValue]::new('Bearer',$access.accessToken)
    $personal = Post-Json 'links' @{originalUrl='https://example.org/personal';alias='package-personal'}
    $client.DefaultRequestHeaders.Authorization = $null
    $from = [DateTime]::UtcNow.ToString('yyyy-MM-dd')
    $visit = $client.GetAsync("$base/$($personal.shortCode)").Result
    try {
        if ([int]$visit.StatusCode -ne 302 -or $visit.Headers.Location.AbsoluteUri -ne 'https://example.org/personal') { throw 'Personal redirect failed.' }
    } finally { $visit.Dispose() }
    $range = "from=$from&to=$([DateTime]::UtcNow.ToString('yyyy-MM-dd'))"
    $client.DefaultRequestHeaders.Authorization = [Net.Http.Headers.AuthenticationHeaderValue]::new('Bearer',$access.accessToken)
    try {
        $daily = $client.GetStringAsync("$base/api/v1/dashboard/analytics/report?$range").Result | ConvertFrom-Json
        $rank = $client.GetStringAsync("$base/api/v1/dashboard/analytics/top-links?$range").Result | ConvertFrom-Json
        $detail = $client.GetStringAsync("$base/api/v1/links/$($personal.shortCode)/analytics/report?$range").Result | ConvertFrom-Json
        if ($daily.totalClicks -ne 1 -or $rank.shortCode -ne $personal.shortCode -or $rank.clicks -ne 1 -or $detail.clicks.totalClicks -ne 1) { throw 'Personal reports disagree with the counted visit.' }
    } finally { $client.DefaultRequestHeaders.Authorization = $null }
    if ($Production) {
        if ($link.shortUrl -notlike 'https://short.example/*') { throw 'Unexpected public short URL.' }
        if ([int]$client.GetAsync("$base/actuator/metrics").Result.StatusCode -ne 404) { throw 'Metrics exposed on public port.' }
        foreach ($endpoint in @('health/readiness', 'health/liveness', 'metrics/links.reports.pending', 'metrics/http.server.requests')) {
            if (!$client.GetAsync("$admin/actuator/$endpoint").Result.IsSuccessStatusCode) { throw "Unavailable: $endpoint" }
        }
    }
    if ($Capacity) {
        # Only exercise links in the disposable instance created by this script.
        $paths = @()
        foreach ($index in 0..3) {
            $payload = [Net.Http.StringContent]::new((@{originalUrl="https://example.org/capacity/$index";alias="capacity-$index"} | ConvertTo-Json), [Text.Encoding]::UTF8, 'application/json')
            try {
                $result = $client.PostAsync("$base/api/v1/urls", $payload).Result
                try { if ([int]$result.StatusCode -ne 201) { throw 'Could not create capacity fixture.' } }
                finally { $result.Dispose() }
            } finally { $payload.Dispose() }
            $paths += "/@capacity-$index"
        }
        $runner = Join-Path $PSScriptRoot 'RedirectCapacity.java'
        foreach ($width in 1,4) {
            & $java $runner $base $width $Requests $Concurrency
            if ($LASTEXITCODE -ne 0) { throw 'Redirect capacity check failed.' }
            for ($index = 0; $index -lt $width; $index++) {
                $expected = [Math]::Floor(($Requests + $width - 1 - $index) / $width)
                if ($width -eq 4 -and $index -eq 0) { $expected += $Requests }
                $details = $client.GetStringAsync("$base/api/v1/urls$($paths[$index])").Result | ConvertFrom-Json
                if ($details.clickCount -ne $expected) { throw "Incorrect click count on $($paths[$index]): expected $expected, got $($details.clickCount)." }
            }
        }
    }
    Write-Output 'Packaged application passed health, creation, redirect and click-count checks.'
} catch {
    foreach ($path in @($logPath, $errorPath)) {
        if (Test-Path -LiteralPath $path) { Get-Content -LiteralPath $path -Tail 30 | Write-Warning }
    }
    throw
} finally {
    $env:JWT_SECRET = $priorJwt
    $client.Dispose()
    if ($app) {
        if (!$app.HasExited) { $app.Kill(); $app.WaitForExit() }
        $app.Dispose()
    }
    foreach ($path in @($logPath, $errorPath)) { [IO.File]::Delete($path) }
    if ($Production) { [IO.File]::Delete((Join-Path $work.FullName 'packagecheck.mv.db')) }
    if (!(Get-ChildItem -LiteralPath $work.FullName -Force)) { [IO.Directory]::Delete($work.FullName) }
}
