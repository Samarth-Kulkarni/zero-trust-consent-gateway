# PowerShell Maven Wrapper
param (
    [Parameter(ValueFromRemainingArguments = $true)]
    [string[]]$Args
)

$ErrorActionPreference = "Stop"

$MavenVersion = "3.9.9"
$M2Dir = Join-Path $HOME ".m2"
$WrapperDir = Join-Path $M2Dir "wrapper\dists\apache-maven-$MavenVersion"
$MavenHome = Join-Path $WrapperDir "apache-maven-$MavenVersion"
$MvnExecutable = Join-Path $MavenHome "bin\mvn.cmd"

if (-not (Test-Path $MvnExecutable)) {
    Write-Host "Maven $MavenVersion not found locally. Downloading..." -ForegroundColor Cyan
    New-Item -ItemType Directory -Force -Path $WrapperDir | Out-Null
    $ZipFile = Join-Path $WrapperDir "apache-maven-$MavenVersion-bin.zip"
    $DownloadUrl = "https://repo.maven.apache.org/maven2/org/apache/maven/apache-maven/$MavenVersion/apache-maven-$MavenVersion-bin.zip"
    
    [Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
    Invoke-WebRequest -Uri $DownloadUrl -OutFile $ZipFile -UseBasicParsing
    
    Write-Host "Extracting Maven $MavenVersion..." -ForegroundColor Cyan
    Expand-Archive -Path $ZipFile -DestinationPath $WrapperDir -Force
    Remove-Item -Path $ZipFile -Force
    Write-Host "Maven installed at: $MavenHome" -ForegroundColor Green
}

& "$MvnExecutable" @Args
exit $LASTEXITCODE
