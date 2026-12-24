[CmdletBinding()]
param(
 [Parameter(Mandatory)][string]$BaseA725,
 [Parameter(Mandatory)][string]$AsmJar,
 [Parameter(Mandatory)][string]$Jdk25,
 [ValidatePattern('^[A-Za-z0-9_-]+$')][string]$OutputName='paper-layout142-rebuilt'
)
$ErrorActionPreference='Stop'
$project=(Resolve-Path -LiteralPath (Join-Path $PSScriptRoot '..')).Path
$artifacts=Join-Path $project 'artifacts'
if(!(Test-Path -LiteralPath $artifacts)){New-Item -ItemType Directory -Path $artifacts|Out-Null}
$target=Join-Path $artifacts $OutputName
if(Test-Path -LiteralPath $target){throw "Output already exists: $target"}
$BaseA725=(Resolve-Path -LiteralPath $BaseA725).Path
$AsmJar=(Resolve-Path -LiteralPath $AsmJar).Path
if((Get-FileHash -LiteralPath $AsmJar).Hash -ne 'AE4E6E10D59D0A1500317764B21881AD883F8550E33C66E6142F7032C6FB566C'){throw 'Expected exact ASM 9.11.1 from Paper runtime library manifest'}
$Jdk25=(Resolve-Path -LiteralPath $Jdk25).Path
if((Get-FileHash -LiteralPath $BaseA725).Hash -ne 'A725D24F04C68967196DA9B42C5F9DD3787A5A9724BDDD49B07C3FEC5AD081F1'){throw 'Expected exact A725 baseline'}
New-Item -ItemType Directory -Path $target|Out-Null
$classes=Join-Path $target 'classes'
& "$Jdk25\bin\javac" --release 25 -cp $AsmJar -d $classes (Join-Path $project 'src/paper/cn/bigblackdog/backpacks/integration/ReleaseDataLayout.java') (Join-Path $PSScriptRoot 'PatchLayout142.java')
if($LASTEXITCODE -ne 0){throw 'javac failed'}
$out=Join-Path $target 'DogBackpacks-1.0-layout142-r2-local-candidate.jar'
& "$Jdk25\bin\java" -cp "$classes;$AsmJar" PatchLayout142 $BaseA725 $out $classes
if($LASTEXITCODE -ne 0){throw 'exact A725 assembly failed'}
Get-FileHash -Algorithm SHA256 -LiteralPath $out
