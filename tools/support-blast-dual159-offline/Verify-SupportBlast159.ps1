[CmdletBinding()]
param([Parameter(Mandatory)][string]$JavaHome,[Parameter(Mandatory)][string]$PaperHome,
 [Parameter(Mandatory)][string]$InputJar,[Parameter(Mandatory)][string]$CraftEngine,
 [Parameter(Mandatory)][string]$OutputDir)
$ErrorActionPreference='Stop'
function Hash($p,$e) {if((Get-FileHash -LiteralPath $p -Algorithm SHA256).Hash -cne $e){throw "SHA-256 mismatch: $p"}}
function Run($exe,[string[]]$argsForCommand) { & $exe @argsForCommand; if($LASTEXITCODE){throw "Offline check failed: $exe ($LASTEXITCODE)"} }
$InputJar=(Resolve-Path -LiteralPath $InputJar).Path
$CraftEngine=(Resolve-Path -LiteralPath $CraftEngine).Path
$PaperHome=(Resolve-Path -LiteralPath $PaperHome).Path
$javac=Join-Path $JavaHome 'bin/javac.exe'
$java=Join-Path $JavaHome 'bin/java.exe'
$runtime=Join-Path $PaperHome 'versions/26.3/paper-26.3.jar'
$bundle=Join-Path $PaperHome 'paper.jar'
Hash $InputJar '8A6D07453780DCE8578D5E510733DB55E83F6CE86EFFD5C9A5E1BF19A76686FF'
Hash $bundle '2279E4E07120679C8847EEE24565B37494B8189B7FD9F33767A3757F2F041364'
Hash $runtime '8F7A7E5BCF7C0554866B8786AA91255355F4E2F51C7B37DFB04C28A4B6488DE8'
Hash $CraftEngine 'DB19ED94236963FB367C2D134A6D5538AF2426943E3C3B54CFBEBC7CAA0D76C5'
Add-Type -AssemblyName System.IO.Compression.FileSystem
$zip=[IO.Compression.ZipFile]::OpenRead($bundle)
try {$reader=[IO.StreamReader]::new($zip.GetEntry('META-INF/libraries.list').Open()); try {$listed=$reader.ReadToEnd() -split "`n"} finally {$reader.Dispose()}} finally {$zip.Dispose()}
$dependencies=@(foreach($line in $listed) {if($line.Trim()){$parts=$line.Trim() -split "`t";$lib=Join-Path "$PaperHome/libraries" $parts[-1];Hash $lib ($parts[0].ToUpperInvariant());$lib}})
$cp="$runtime;"+($dependencies -join ';')
if(Test-Path -LiteralPath $OutputDir){throw 'Output must be a new directory'}
$work=(New-Item -ItemType Directory -Path $OutputDir).FullName
$jar=Join-Path $work 'DogBackpacks-SupportBlastDual159-OFFLINE.jar'
Push-Location -LiteralPath $work
try {
 Run $javac @('--release','25','-encoding','UTF-8','-cp',"$InputJar;$cp",'-d',$work,"$PSScriptRoot/SupportBlast157.java","$PSScriptRoot/RepackBlastDual159.java")
 Run $java @('-cp',$work,'RepackBlastDual159',$InputJar,$work,$jar)
 Hash $jar '138D7FF7992EE7F1AD5E0BBC34B248F8B23ECD56A3D00775235D7F7F349ABC0F'
 Run $javac @('--release','25','-encoding','UTF-8','-cp',"$jar;$cp;$CraftEngine",'-d',$work,"$PSScriptRoot/SupportBlast157Checks.java")
 Run $java @('-Xverify:all',"-Djava.io.tmpdir=$work",'-cp',"$jar;$work;$cp;$CraftEngine",'cn.bigblackdog.backpacks.integration.SupportBlast157Checks')
} finally {Pop-Location}
