$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$bytes = [Security.Cryptography.RandomNumberGenerator]::GetBytes(48)
$encoded = [Convert]::ToBase64String($bytes).Replace('+', 'x').Replace('/', 'y').Replace('=', 'z')
$password = 'Tl!' + $encoded
$sqlPath = Join-Path $PSScriptRoot 'bootstrap-login.sql'
$localProperties = Join-Path $root 'application-local.properties'
$sql = @"
IF NOT EXISTS (SELECT 1 FROM sys.sql_logins WHERE name = N'timeless_app')
    CREATE LOGIN [timeless_app] WITH PASSWORD = N'$password', CHECK_POLICY = ON, CHECK_EXPIRATION = OFF;
ELSE
    ALTER LOGIN [timeless_app] WITH PASSWORD = N'$password', CHECK_POLICY = ON, CHECK_EXPIRATION = OFF;
GO
USE [TimeLess];
IF NOT EXISTS (SELECT 1 FROM sys.database_principals WHERE name = N'timeless_app')
    CREATE USER [timeless_app] FOR LOGIN [timeless_app];
ALTER ROLE [db_datareader] ADD MEMBER [timeless_app];
ALTER ROLE [db_datawriter] ADD MEMBER [timeless_app];
GO
"@
try {
    Set-Content -LiteralPath $sqlPath -Value $sql -Encoding utf8
    Set-Content -LiteralPath $localProperties -Value "spring.datasource.username=timeless_app`nspring.datasource.password=$password" -Encoding ascii
    & sqlcmd -S localhost -E -C -b -i $sqlPath -o 'NUL'
    if ($LASTEXITCODE -ne 0) { throw 'SQL login bootstrap failed.' }
    Write-Output 'Local TimeLess SQL login configured; password saved only in ignored local properties.'
}
finally {
    if (Test-Path -LiteralPath $sqlPath) { Remove-Item -LiteralPath $sqlPath -Force }
    [Array]::Clear($bytes, 0, $bytes.Length)
    $password = $null
    $encoded = $null
}
