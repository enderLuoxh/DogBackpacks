param(
 [Parameter(Mandatory)][string]$JavaHome,
 [Parameter(Mandatory)][string]$Baseline,
 [Parameter(Mandatory)][ValidatePattern('^[0-9a-fA-F]{64}$')][string]$BaselineSha,
 [Parameter(Mandatory)][string]$PaperClasspath,
 [Parameter(Mandatory)][string]$Asm,
 [Parameter(Mandatory)][string]$Output
)
$ErrorActionPreference='Stop'
$root=Split-Path -Parent $PSScriptRoot
$j=Join-Path $JavaHome 'bin'
$base=(Resolve-Path -LiteralPath $Baseline).ProviderPath
if((Get-FileHash -LiteralPath $base).Hash -ne $BaselineSha){throw 'approved baseline pin mismatch'}
$Output=[IO.Path]::GetFullPath($Output)
if(Test-Path -LiteralPath $Output){throw 'Choose a fresh offline verification output directory'}
New-Item -ItemType Directory -Path "$Output\classes","$Output\tests","$Output\tools","$Output\fixture" -Force|Out-Null
function Invoke-Native([string]$exe,[string[]]$cli){
   $argsFile=Join-Path $Output 'argv.txt'
   $cli | ForEach-Object {'"'+$_.Replace('\','/')+'"'} | Set-Content -LiteralPath $argsFile -Encoding UTF8
   & (Join-Path $j $exe) "@$argsFile"
   if($LASTEXITCODE){throw "offline $exe failed ($LASTEXITCODE)"}
}
$cp="$base;$PaperClasspath"
$src="$root\src\paper\cn\bigblackdog\backpacks\integration\ArmorStandBackProjection151.java"
Invoke-Native 'javac.exe' @('--release','25','-proc:none','-encoding','UTF-8','-cp',$cp,'-d',"$Output\classes",$src)
Invoke-Native 'javac.exe' @('--release','25','-proc:none','-encoding','UTF-8','-cp',$Asm,'-d',"$Output\tools","$PSScriptRoot\PatchArmorStandProjection151.java")
$jar="$Output\DogBackpacks-ArmorStand-View151-OFFLINE.jar"
Invoke-Native 'java.exe' @('-Xverify:all','-cp',"$Output\tools;$Asm",'PatchArmorStandProjection151',$base,$BaselineSha,"$Output\classes",$jar)
$cp="$jar;$PaperClasspath";$src="$root\src\test\paper\public-beta\ArmorStandProjection151Checks.java"
Invoke-Native 'javac.exe' @('--release','25','-proc:none','-encoding','UTF-8','-cp',$cp,'-d',"$Output\tests",$src)
Push-Location "$Output\fixture"
try {
    Invoke-Native 'java.exe' @("-Djava.io.tmpdir=$Output",'-Xverify:all','-cp',"$Output\tests;$cp",'cn.bigblackdog.backpacks.integration.ArmorStandProjection151Checks')
} finally {Pop-Location}
Get-FileHash -LiteralPath $jar
