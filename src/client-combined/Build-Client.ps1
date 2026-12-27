param(
    [Parameter(Mandatory)][string]$UniversalJar,
    [Parameter(Mandatory)][string]$MinecraftJar,
    [Parameter(Mandatory)][string]$PrinterFixtureJar,
    [Parameter(Mandatory)][string[]]$CompileDependencies,
    [string]$Python='python',
    [string]$Javac='javac',
    [switch]$RecheckAbi
)
$ErrorActionPreference='Stop'
$root=$PSScriptRoot
$universal=(Resolve-Path -LiteralPath $UniversalJar).Path
if((Get-FileHash -LiteralPath $universal).Hash -ne 'F782BFAD77AF78FA358AB720771D90807F039BA19CBAEA0588E51BC4FB201EA4'){throw 'Unexpected universal companion SHA-256'}
if($RecheckAbi){
    & $Python "$root\verify_abi.py"
    if($LASTEXITCODE){throw 'ABI analysis failure'}
}
& $Python "$root\generate_mixins.py"
if($LASTEXITCODE){throw 'Route generation failure'}
$dest=Join-Path $root 'classes'
[void][IO.Directory]::CreateDirectory($dest)
$inputs=@($CompileDependencies)+@($universal,$MinecraftJar,$PrinterFixtureJar)
$cp=($inputs | ForEach-Object {(Resolve-Path -LiteralPath $_).Path}) -join [IO.Path]::PathSeparator
$sources=@(Get-ChildItem -LiteralPath $root -Filter '*.java' -File |
 Where-Object Name -NotIn 'ColdKnot.java','VerifyView.java' | ForEach-Object FullName)
$sources+=@(Get-ChildItem -LiteralPath "$root\generated","$root\printer-mixins" -Filter '*.java' -File | ForEach-Object FullName)
& $Javac --release 21 -encoding UTF-8 -proc:none -cp $cp -d $dest @sources
if($LASTEXITCODE){throw 'Client compilation failure'}
& $Python "$root\package.py" $universal
if($LASTEXITCODE){throw 'Packaging failure'}
