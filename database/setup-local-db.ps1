$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$bytes = [Security.Cryptography.RandomNumberGenerator]::GetBytes(48)
$encoded = [Convert]::ToBase64String($bytes).Replace('+', 'x').Replace('/', 'y').Replace('=', 'z')
$password = 'Mh!' + $encoded
$sqlPath = Join-Path $PSScriptRoot 'bootstrap-login.sql'
$localProperties = Join-Path $root 'application-local.properties'
$sql = @"
IF NOT EXISTS (SELECT 1 FROM sys.sql_logins WHERE name = N'myhug_app')
    CREATE LOGIN [myhug_app] WITH PASSWORD = N'$password', CHECK_POLICY = ON, CHECK_EXPIRATION = OFF;
ELSE
    ALTER LOGIN [myhug_app] WITH PASSWORD = N'$password', CHECK_POLICY = ON, CHECK_EXPIRATION = OFF;
GO
USE [MyHug];
IF NOT EXISTS (SELECT 1 FROM sys.database_principals WHERE name = N'myhug_app')
    CREATE USER [myhug_app] FOR LOGIN [myhug_app];
ALTER ROLE [db_datareader] ADD MEMBER [myhug_app];
ALTER ROLE [db_datawriter] ADD MEMBER [myhug_app];
GO
"@
try {
    Set-Content -LiteralPath $sqlPath -Value $sql -Encoding utf8
    & sqlcmd -S localhost -E -C -b -i $sqlPath -o 'NUL'
    if ($LASTEXITCODE -ne 0) { throw 'SQL login bootstrap failed.' }
    $existing = if (Test-Path -LiteralPath $localProperties) { [IO.File]::ReadAllText($localProperties) } else { '' }
    $preserved = $existing -split '\r?\n' | Where-Object { $_ -notmatch '^spring\.datasource\.(username|password)=' }
    $updated = ($preserved -join "`n").TrimEnd() + "`nspring.datasource.username=myhug_app`nspring.datasource.password=$password`n"
    [IO.File]::WriteAllText($localProperties, $updated, [Text.UTF8Encoding]::new($false))
    Write-Output 'Local MyHug SQL login configured; password saved only in ignored local properties.'
}
finally {
    if (Test-Path -LiteralPath $sqlPath) { Remove-Item -LiteralPath $sqlPath -Force }
    [Array]::Clear($bytes, 0, $bytes.Length)
    $password = $null
    $encoded = $null
}
