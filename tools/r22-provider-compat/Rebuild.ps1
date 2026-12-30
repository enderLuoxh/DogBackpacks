[CmdletBinding()]
param([Parameter(Mandatory)][string]$InputJar,
      [Parameter(Mandatory)][string]$OutputJar,
      [Parameter(Mandatory)][string]$WorkDir,
      [string]$PaperHome='D:\project\PaperGeyserSurvival',
      [string]$JavaHome='D:\Java\25')
$ErrorActionPreference='Stop'
$PSNativeCommandUseErrorActionPreference=$true
$InputJar=(Resolve-Path -LiteralPath $InputJar).Path
$PaperHome=(Resolve-Path -LiteralPath $PaperHome).Path
if((Get-FileHash -LiteralPath $InputJar -Algorithm SHA256).Hash -ne '6AFEE673213B8D178FBE47FB840929A5DFDB1F48EB31F7B327544B4E8ACC7778'){throw 'Expected authoritative formal r22 input'}
if(Test-Path -LiteralPath $OutputJar){throw 'Use a fresh candidate output path; existing output retained'}
Add-Type -AssemblyName System.IO.Compression.FileSystem
$z=[IO.Compression.ZipFile]::OpenRead((Join-Path $PaperHome 'paper.jar'))
try{
 $r=[IO.StreamReader]::new($z.GetEntry('META-INF/libraries.list').Open())
 try{$listed=$r.ReadToEnd() -split [char]10}finally{$r.Dispose()}
}finally{$z.Dispose()}
$deps=@(foreach($line in $listed){if($line.Trim()){
 $columns=$line.Trim() -split [char]9
 $lib=Join-Path (Join-Path $PaperHome 'libraries') $columns[-1]
 if((Get-FileHash -LiteralPath $lib -Algorithm SHA256).Hash -ne $columns[0].ToUpperInvariant()){throw "Different Paper dependency: $lib"}
 $lib
}})
$asm=$deps | Where-Object { $_ -match '[\\/]asm(?:-tree)?-9\.11\.1\.jar$' }
if($asm.Count -ne 2){throw 'Expected ASM and ASM tree from the build 273 server'}
$asmCp=$asm -join ';'
$compileCp=$InputJar+';'+($deps -join ';')
$classes=Join-Path $WorkDir 'classes'
$tools=Join-Path $WorkDir 'tools'
$null=New-Item -ItemType Directory -Path $classes,$tools -Force
$j=Join-Path $JavaHome 'bin'
& "$j/javac.exe" --release 25 -proc:none -encoding UTF-8 -cp $asmCp -d $tools "$PSScriptRoot/BuildR22.java" "$PSScriptRoot/FormalMethodAudit.java"
& "$j/javac.exe" --release 25 -proc:none -encoding UTF-8 -cp $compileCp -d $classes "$PSScriptRoot/Pair26122.java"
& "$j/java.exe" -cp "$tools;$asmCp" BuildR22 $InputJar $classes
Copy-Item -LiteralPath $InputJar -Destination $OutputJar
& "$j/jar.exe" --update --file $OutputJar --date=2026-12-30T10:00:00Z -C $classes cn
& "$j/java.exe" -cp "$tools;$asmCp" FormalMethodAudit $InputJar $OutputJar
Get-FileHash -LiteralPath $OutputJar -Algorithm SHA256