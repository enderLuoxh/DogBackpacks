param([string]$Version='26.4',[int]$Java=25,[switch]$Printer)
$ErrorActionPreference='Stop'
$w=$PSScriptRoot
$lib=
$client=Join-Path "$w\abi-input\$Version" 'client.jar'
$loader="$lib\net\fabricmc\fabric-loader\0.20.1\fabric-loader-0.20.1.jar"
$flavor=if($Printer){"printer-$Version"}else{$Version};$game=Join-Path $w "tests\knot-$flavor"
[void][IO.Directory]::CreateDirectory("$game\mods")
[void][IO.Directory]::CreateDirectory("$game\classes")
$mixins=Get-ChildItem -LiteralPath "$lib\net\fabricmc\sponge-mixin" -Recurse -Filter '*.jar' |% FullName
$asm=Get-ChildItem -LiteralPath "$lib\org\ow2\asm" -Recurse -Filter '*9.10.1.jar'|% FullName
$rest=Get-ChildItem -LiteralPath $lib -Recurse -Filter '*.jar'| ? {$_.FullName -notmatch '\\net\\fabricmc\\|\\org\\ow2\\asm\\|natives|forge|mixin|modlauncher'}|% FullName
$map=Join-Path "$w\abi-input\$Version" 'intermediary.jar'
$deps=@($loader,$client)+@($mixins)+@($asm)+@($rest)
if($Version.StartsWith('1.21') -and (Test-Path -LiteralPath $map)){$deps+=@($map)}
$cp=$deps -join ';'
& (Join-Path $Jdk25 "bin/javac.exe") --release 21 -proc:none -cp $loader -d "$game\classes" "$w\ColdKnot.java"
if($LASTEXITCODE){throw 'ColdKnot compile failed'}
$mod=Get-ChildItem -LiteralPath $w -File -Filter '*View-Printer-Fabric*.jar'|select -First 1
Copy-Item -LiteralPath $mod.FullName -Destination "$game\mods\dogbackpacks-client.jar" -Force
if($Printer){
    if($Version -ne '26.4'){throw 'Loaded printer fixture is pinned to 26.4 only'}
    $libs="$w\printer-fixtures"
    foreach($n in 'litematica-fabric-26.4-0.30.0.jar','malilib-fabric-26.4-0.31.0.jar'){
        Copy-Item -LiteralPath "$libs\$n" -Destination "$game\mods" -Force
    }
    $sak=$libs
    Copy-Item -LiteralPath "$sak\fabric-api.jar" -Destination "$game\mods" -Force
    Copy-Item -LiteralPath "$sak\printer-vbH80yTd.jar" -Destination "$game\mods" -Force
}
$abi=(Get-Content -LiteralPath "$w\abi-results.json" -Raw|ConvertFrom-Json).rows|? version -eq $Version
$target=if($abi){$abi.render[0].Replace('/','.')}else{'-'}
$javaExe=Join-Path $GameJdk "bin/java.exe"
$argsFile="$game\launch.args"
$launch=@('-Xmx1G','-Djava.awt.headless=true','-Dfile.encoding=UTF-8',('"-Dfabric.gameJarPath='+$client.Replace('\','/')+'"'),'-cp',('"'+("$game\classes;$cp").Replace('\','/')+'"'),'ColdKnot',('"'+$game.Replace('\','/')+'"'),$Version,$target)
if($Printer){$launch+=@("me.aleksilassila.litematica.printer.guides.Guide")};[IO.File]::WriteAllLines($argsFile,$launch,[Text.UTF8Encoding]::new($false))
Push-Location -LiteralPath $game
try {& $javaExe "@$argsFile";exit $LASTEXITCODE}finally{Pop-Location}
