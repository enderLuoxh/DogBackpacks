param(
    [Parameter(Mandatory)][string]$JavaHome,
    [Parameter(Mandatory)][string]$PaperBundlerJar,
    [Parameter(Mandatory)][string]$PatchedPaperJar,
    [Parameter(Mandatory)][string]$PaperLibraries,
    [Parameter(Mandatory)][string]$DogBackpacksJar,
    [Parameter(Mandatory)][string]$FixtureInputs,
    [Parameter(Mandatory)][string]$Output
)
$ErrorActionPreference='Stop'
$repo=Split-Path -Parent $PSScriptRoot
$out=[IO.Path]::GetFullPath($Output)
if(Test-Path -LiteralPath $out){throw 'Provide a new directory for detached output'}
function ExactJar([string]$name,[string]$digest){
    $path=(Resolve-Path -LiteralPath $name).Path
    if((Get-FileHash -Algorithm SHA256 -LiteralPath $path).Hash -ne $digest){throw "Unexpected offline input: $name"}
    return $path
}
$bundle=ExactJar $PaperBundlerJar '2279E4E07120679C8847EEE24565B37494B8189B7FD9F33767A3757F2F041364'
$patched=ExactJar $PatchedPaperJar '8F7A7E5BCF7C0554866B8786AA91255355F4E2F51C7B37DFB04C28A4B6488DE8'
$dog=ExactJar $DogBackpacksJar 'F04A0C556B17B7BE84889870590EDD700D1B8DE1432EE4BB665F226BCE8438DD'
$libs=(Resolve-Path -LiteralPath $PaperLibraries).Path
$inputs=[ordered]@{
    'Multiverse-Inventories.jar'='6E58E89009283F4BE8658ABE2B7E46C482010CECCF3C8E0B0E8CA6A0A114FF92'
    'Multiverse-Core.jar'='BC3F34E2D747FDF024F44868747BB016B08FA11D98CCB4FFCAC958F083151A83'
    'DogWarzone.jar'='4F9E8D1AADEE7834570AEA0B6CD1405D4BCCF8CC854F0CAA2ACE780F3D0C746C'
    'DogSaturdayGames.jar'='071254EE798C1D2E7327767C259FF21094D4E54BF8851EFCA7D0FBDCBCBF2974'
    'DogServerCore.jar'='B8D650B5BF55BCA53AD5804FD9680B69C50FC1CD13B3E7C39265A0BB48320FD2'
    'InventoryRollbackPlus.jar'='864825FA34FC2AEB10189F87AFB767F418A6C0A32786F257730C5785CA9CF205'
}
$plugins=@(foreach($name in $inputs.Keys){ExactJar (Join-Path $FixtureInputs $name) $inputs[$name]})
Add-Type -AssemblyName System.IO.Compression.FileSystem
$archive=[IO.Compression.ZipFile]::OpenRead($bundle)
try {
    $reader=[IO.StreamReader]::new($archive.GetEntry('META-INF/libraries.list').Open())
    try {$listing=$reader.ReadToEnd()} finally {$reader.Dispose()}
} finally {$archive.Dispose()}
$libraries=@(foreach($line in ($listing -split '\r?\n' | Where-Object {$_})){
    $parts=$line.Split("`t")
    if($parts.Length -ne 3 -or $parts[2] -notmatch '^[A-Za-z0-9_./+\-]+\.jar$' -or $parts[2].Contains('..')){throw 'Unexpected Paper library path'}
    ExactJar (Join-Path $libs $parts[2]) $parts[0]
})
$classPath=(@($patched)+$libraries+@($dog)+$plugins)-join ';'
if("$out;$classPath;$repo" -match '[^\x20-\x7E]'){throw 'Use ASCII path names for Windows JDK argument-file compatibility'}
New-Item -ItemType Directory -Path "$out/classes","$out/fixture" | Out-Null
function Invoke-Offline([string]$bin,[string[]]$cli){
    $params=Join-Path $out 'argv.txt'
    [IO.File]::WriteAllLines($params,[string[]]($cli | ForEach-Object {'"'+$_.Replace('\','/')+'"'}),[Text.UTF8Encoding]::new($false))
    & (Join-Path $JavaHome "bin/$bin.exe") "@$params"
    if($LASTEXITCODE){throw "$bin returned $LASTEXITCODE"}
}
Invoke-Offline javac @('--release','25','-proc:none','-encoding','UTF-8','-cp',$classPath,'-d',"$out/classes","$repo/src/test/paper/public-beta/EquipmentRestore152Checks.java")
Push-Location "$out/fixture"
try {
    foreach($phase in @('paper','multiverse','warzone','saturday','rollback')){
        Invoke-Offline java @('-Xverify:all',"-Djava.io.tmpdir=$out",'-cp',"$out/classes;$classPath",'cn.bigblackdog.backpacks.integration.EquipmentRestore152Checks',$phase)
    }
} finally {Pop-Location}
