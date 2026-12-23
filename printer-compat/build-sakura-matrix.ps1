param(
  [string[]]$Minecraft=@('26.4','26.4.1','26.3','26.2','26.1.2','26.1.1','26.1'),
  [string]$JavaRoot="D:\Java\25",
  [string]$LibraryRoot="D:\Axolotl_MC_Data\meta\libraries",
  [switch]$RefreshMetadata,
  [string]$BuildFolder="build/sakura-fast",
  [ValidateSet("sakura","fourth","k1nse","john")][string]$Adapter="sakura"
)
$ErrorActionPreference='Stop'
$ProgressPreference='SilentlyContinue'
$PSNativeCommandUseErrorActionPreference=$false
Set-Location -LiteralPath $PSScriptRoot
$java=Join-Path $JavaRoot 'bin\java.exe'
$javac=Join-Path $JavaRoot 'bin\javac.exe'
$javap=Join-Path $JavaRoot 'bin\javap.exe'
$jar=Join-Path $JavaRoot 'bin\jar.exe'
$loader=Join-Path $LibraryRoot "net\fabricmc\fabric-loader\0.20.1\fabric-loader-0.20.1.jar"
$mixin=Join-Path $LibraryRoot "net\fabricmc\sponge-mixin\0.17.5+mixin.0.8.7\sponge-mixin-0.17.5+mixin.0.8.7.jar"
$types=@(Get-ChildItem -LiteralPath $LibraryRoot -Recurse -File -Filter '*.jar' | Where-Object { $_.FullName -match '\\(netty|brigadier|datafixerupper|authlib|gson|guava|commons-lang3|jetbrains|fastutil|slf4j-api)\\'})
$heads=@{
  '26.4'=@('vbH80yTd','hTDboJIa')
  '26.4.1'=@('hTDboJIa')
  '26.3'=@('gnQ8CGTG','puygNuXW')
  '26.2'=@('7l7ihnI0')
  '26.1.2'=@('clpyvKQr')
  '26.1.1'=@('clpyvKQr')
  '26.1'=@('clpyvKQr','3lN1VDiY')
}
$modId='3llatzyE'
$printerMod='litematica_printer'
if($Adapter -eq 'fourth'){
  $modId='Im0hpzfN'
  $printerMod='litematica-printer'
  if($BuildFolder -eq 'build/sakura-fast'){$BuildFolder='build/fourth-matrix'}
  $heads=@{
    '26.4'=@('SXDpJYUm','a7SqUMSb')
    '26.4.1'=@('a7SqUMSb')
    '26.3'=@('FmL7Xd14')
    '26.2'=@('gky3pKDF')
    '26.1.2'=@('WqseV7wg')
    '26.1.1'=@('WqseV7wg')
    '26.1'=@('WqseV7wg')
  }
}
if($Adapter -eq 'k1nse'){
  $printerMod='litematica-printer'
  if($BuildFolder -eq 'build/sakura-fast'){$BuildFolder='build/k1nse-matrix'}
  $heads=@{
    '26.3'=@('26.3')
    '26.2'=@('26.2')
    '26.1.2'=@('26.1.2')
    '26.1.1'=@('26.1.2')
    '26.1'=@('26.1.2')
  }
}
if($Adapter -eq 'john'){
  $printerMod='litematica-printer'
  if($BuildFolder -eq 'build/sakura-fast'){$BuildFolder='build/john-matrix'}
  $heads=@{'26.3'=@('26.3'); '26.1.2'=@('26.1.2')}
}
$mcManifest='https://piston-meta.mojang.com/mc/game/version_manifest_v2.json'
$buildRoot=Join-Path $PSScriptRoot $BuildFolder
$dist=Join-Path $PSScriptRoot ("dist/"+$Adapter)
New-Item -ItemType Directory -Force $buildRoot,$dist | Out-Null
Add-Type -AssemblyName System.IO.Compression.FileSystem
function GetOfficialFile([string]$url,[string]$out,[string]$hash,[string]$algorithm,[string]$expectedHost) {
  if($url -notmatch '^https://' -or ([uri]$url).Host -ne $expectedHost){throw "Unexpected download host: $url"}
  if(!(Test-Path -LiteralPath $out) -or (Get-FileHash -LiteralPath $out -Algorithm $algorithm).Hash -ne $hash){
    $staging=$out+'.download'
    & curl.exe --silent --show-error --fail --location --proto-redir =https --connect-timeout 8 --max-time 60 --output $staging $url
    if($LASTEXITCODE){throw "Official dependency unavailable: $url"}
    if((Get-FileHash -LiteralPath $staging -Algorithm $algorithm).Hash -ne $hash){throw "Download digest differs: $out"}
    Move-Item -LiteralPath $staging -Destination $out -Force
  }
  return $out
}
function EntryText([IO.Compression.ZipArchive]$archive,[string]$name){
  $entry=$archive.GetEntry($name)
  if(!$entry){throw "Missing $name"}
  $sr=[IO.StreamReader]::new($entry.Open())
  try{$sr.ReadToEnd()}finally{$sr.Dispose()}
}
function TryResolve([string]$mc,[string]$work){
  $lock=Join-Path $work metadata.json
  $vendorLock = @{sakura='sakura-fast';fourth='fourth-matrix';k1nse='k1nse-matrix';john='john-matrix'}[$Adapter]
  $archiveLock=Join-Path $PSScriptRoot ("locks/"+$vendorLock+"/"+$mc+"/metadata.json")
  if(!$RefreshMetadata -and (Test-Path -LiteralPath $archiveLock)){return (Get-Content -LiteralPath $archiveLock -Raw | ConvertFrom-Json)}
  if((Test-Path -LiteralPath $lock)-and !$RefreshMetadata){return (Get-Content -LiteralPath $lock -Raw|ConvertFrom-Json)}
  $v=@((Invoke-RestMethod -TimeoutSec 30 $mcManifest).versions | Where-Object id -eq $mc)[0]
  if(!$v -or ([uri]$v.url).Host -ne 'piston-meta.mojang.com'){throw "No verified Mojang metadata for $mc"}
  $meta=Join-Path $work game.json
  $null=GetOfficialFile $v.url $meta $v.sha1 SHA1 'piston-meta.mojang.com'
  $game=(Get-Content -LiteralPath $meta -Raw | ConvertFrom-Json).downloads.client
  $apiList=Invoke-RestMethod -TimeoutSec 30 ('https://api.modrinth.com/v2/project/P7dR8mSH/version?game_versions='+[uri]::EscapeDataString(('["'+$mc+'"]')))
  $api=@($apiList | Where-Object {$_.version_type -eq 'release' -and $_.version_number.EndsWith("+$mc") })[0]
  if(!$api){$api=@($apiList | Where-Object version_type -eq 'release')[0]}
  if(!$api -or $api.project_id -ne 'P7dR8mSH' -or $api.game_versions -notcontains $mc){throw 'No verified Fabric API release'}
  $printers=@(foreach($id in $heads[$mc]){
    if($Adapter -eq 'k1nse'){
      [pscustomobject]@{
        id=$id; title='K1nse ZzYoK 1.1.0+261220'; version='1.1.0+261220'; date='2026-12-19T18:59:53Z';
        url='https://github.com/K1nse-91/litematica-Printer/releases/download/v1.1.0%2B261220/litematica-printer-26.1-26.3-ZzYoK-1.1.0%2B261220.jar';
        hash='cf5c848c22849c0afdc20dfde0afa1aeaeb0bd77c5fcc847e1676c8d781bc789'
      }
      continue
    }
    if($Adapter -eq 'john'){
      $digest=if($id -eq '26.3'){'6a3d427a502ae2c7e5ddb56c08613876167939d01276ea0246b2bbfc151fffd1'}
              else{'e81256ebc0231b2863730c5e3263d2d8857d45bc3920d22682c75a51e8d5a7d4'}
      [pscustomobject]@{id=$id; title='JohnMuyuan 0.9.2'; version='0.9.2'; date='2026-10-20T13:46:06Z';
        url=("https://github.com/JohnMuyuan/litematica-printer/releases/download/v0.9.2/litematica-printer-0.9.2%2Bmc"+$id+".jar");
        hash=$digest}
      continue
    }
    $p=Invoke-RestMethod -TimeoutSec 30 "https://api.modrinth.com/v2/version/$id"
    if($p.project_id -ne $modId -or $p.game_versions -notcontains $mc -or $p.loaders -notcontains 'fabric'){
      throw "Not an approved printer release for ${mc}: $id"
    }
    $f=@($p.files | Where-Object primary)[0]
    if(!$f){throw "No primary file for $id"}
    [pscustomobject]@{id=$id; title=$p.name; version=$p.version_number; date=$p.date_published; url=$f.url; hash=$f.hashes.sha512}
  })
  $f=@($api.files|Where-Object primary)[0]
  if(!$f){throw 'Fabric API primary file missing'}
  $meta=[pscustomobject]@{ game=$game; api=[pscustomobject]@{id=$api.id; version=$api.version_number;url=$f.url;hash=$f.hashes.sha512}; printers=$printers }
  [IO.File]::WriteAllText($lock,($meta|ConvertTo-Json -Depth 7))
  return $meta
}
$summary=@(foreach($mc in $Minecraft){
 try{
  if(!$heads.ContainsKey($mc)){throw "Unreviewed game target $mc"}
  $extras=Join-Path $buildRoot 'mixinextras-fabric-0.5.5.jar'
  if($Adapter -in @('john','k1nse')){
    $loaderJar=[IO.Compression.ZipFile]::OpenRead($loader)
    try{
      $entry=$loaderJar.GetEntry('META-INF/jars/mixinextras-fabric-0.5.5.jar')
      if(!$entry){throw 'Pinned Fabric Loader does not bundle MixinExtras 0.5.5'}
      $stream=$entry.Open()
      try{$mem=[IO.MemoryStream]::new();$stream.CopyTo($mem);[IO.File]::WriteAllBytes($extras,$mem.ToArray())}
      finally{$stream.Dispose()}
    }finally{$loaderJar.Dispose()}
  }
  $work=Join-Path $buildRoot $mc
  $classes=Join-Path $work ("classes-"+[guid]::NewGuid())
  New-Item -ItemType Directory -Force $work,$classes | Out-Null
  $meta=TryResolve $mc $work
  $candidate=Join-Path (Split-Path $LibraryRoot -Parent) "versions\$mc-0.20.1\$mc-0.20.1.jar"
  $candidate2=Join-Path $PSScriptRoot "cache-inputs\mc-$mc-verified.jar"
  $game=@(@($candidate,$candidate2) | Where-Object {(Test-Path -LiteralPath $_) -and (Get-FileHash -LiteralPath $_ -Algorithm SHA1).Hash -eq $meta.game.sha1})[0]
  $existingGame=Join-Path $PSScriptRoot "build/sakura-fast/$mc/mojang-client.jar"
  if(!$game -and (Test-Path -LiteralPath $existingGame)-and (Get-FileHash -LiteralPath $existingGame -Algorithm SHA1).Hash -eq $meta.game.sha1){
    $game=$existingGame
  }
  if(!$game){$game=GetOfficialFile $meta.game.url "$work\mojang-client.jar" $meta.game.sha1 SHA1 'piston-data.mojang.com'}
  $cacheDirs=@('sakura-fast','fourth-matrix','k1nse-matrix','john-matrix') | ForEach-Object {Join-Path $PSScriptRoot ("build/"+$_)}
  $existingApi=@($cacheDirs | ForEach-Object {Join-Path $_ "$mc/fabric-api.jar"} | Where-Object {
    (Test-Path -LiteralPath $_) -and (Get-FileHash -LiteralPath $_ -Algorithm SHA512).Hash -eq $meta.api.hash
  })[0]
  if($existingApi){$api=$existingApi}
  else{$api=GetOfficialFile $meta.api.url "$work\fabric-api.jar" $meta.api.hash SHA512 'cdn.modrinth.com'}
  $zip=[IO.Compression.ZipFile]::OpenRead($api)
  try{
    $apiEntries=@($zip.Entries | Where-Object Name -Match '^fabric-(api-base|networking-api-v1)-.*\.jar$')
    if($apiEntries.Count -ne 2){throw 'Expected Fabric API base and networking modules'}
    $inner=@(foreach($entry in $apiEntries){
      $out=Join-Path $work $entry.Name
      [IO.File]::WriteAllBytes($out, $( $partStream=$entry.Open(); try{ $copy=[IO.MemoryStream]::new(); $partStream.CopyTo($copy); $copy.ToArray() } finally { $partStream.Dispose() } ))
      $out
    })
  }finally{$zip.Dispose()}
  $versions=@()
  $audits=@(foreach($p in $meta.printers){
    if($Adapter -eq 'k1nse'){
      $cachedOuter=Join-Path $PSScriptRoot "build/fork-audit/k1nse-curl.jar"
      if((Test-Path -LiteralPath $cachedOuter)-and (Get-FileHash -LiteralPath $cachedOuter).Hash -eq $p.hash){$wrapper=$cachedOuter}
      else{$wrapper=GetOfficialFile $p.url "$buildRoot\k1nse-wrapper.jar" $p.hash SHA256 'github.com'}
      $wrapperZip=[IO.Compression.ZipFile]::OpenRead($wrapper)
      try{
        $upstream="$work\printer-$($p.id).jar"
        $part=$wrapperZip.GetEntry("META-INF/jars/$($p.id)-$($p.version).jar")
        if(!$part){throw "No pinned K1nse nested build for $($p.id)"}
        $partStream=$part.Open();try{ $copy=[IO.MemoryStream]::new(); $partStream.CopyTo($copy); [IO.File]::WriteAllBytes($upstream,$copy.ToArray()) } finally { $partStream.Dispose() }
      }finally{$wrapperZip.Dispose()}
    }elseif($Adapter -eq 'john'){
      $cached=Join-Path $PSScriptRoot ("build/fork-audit/john"+$mc+".jar")
      if((Test-Path -LiteralPath $cached)-and (Get-FileHash -LiteralPath $cached).Hash -eq $p.hash){$upstream=$cached}
      else{$upstream=GetOfficialFile $p.url "$work\john.jar" $p.hash SHA256 'github.com'}
    }else{
      $cachedFourth=Join-Path $PSScriptRoot "build/fork-audit/4th-26.4.1.jar"
      if($Adapter -eq 'fourth' -and $p.id -eq 'a7SqUMSb' -and (Test-Path -LiteralPath $cachedFourth) -and (Get-FileHash -LiteralPath $cachedFourth -Algorithm SHA512).Hash -eq $p.hash){
        $upstream=$cachedFourth
      }else{
        $cachedExact=@($cacheDirs | Where-Object {Test-Path -LiteralPath $_} | ForEach-Object {
          Get-ChildItem -LiteralPath $_ -Directory | ForEach-Object {Join-Path $_.FullName ("printer-"+$p.id+".jar")}
        } | Where-Object {
          (Test-Path -LiteralPath $_)-and (Get-FileHash -LiteralPath $_ -Algorithm SHA512).Hash -eq $p.hash
        })[0]
        if($cachedExact){$upstream=$cachedExact}
        else{$upstream=GetOfficialFile $p.url ("$work\printer-"+$p.id+'.jar') $p.hash SHA512 'cdn.modrinth.com'}
      }
    }
    $zip=[IO.Compression.ZipFile]::OpenRead($upstream)
    try{
      $mf=EntryText $zip 'fabric.mod.json' | ConvertFrom-Json
      if($mf.id -ne $printerMod -or $mf.version -ne $p.version){throw "Unexpected printer mod identity for $($p.id)"}
    }finally{$zip.Dispose()}
    if($Adapter -eq 'sakura'){
    $target='me.aleksilassila.litematica.printer.guides.Guide'
    $bytecode=@(& $javap -p -s -c -cp $upstream $target 2>&1 | ForEach-Object ToString)
    if($LASTEXITCODE -or !($bytecode -match 'getRequiredItem\(net.minecraft.client.player.LocalPlayer\)') -or
        !($bytecode -match '\(Lnet/minecraft/client/player/LocalPlayer;\)Ljava/util/Optional;') -or
        !($bytecode -match 'getRequiredItems\(\)') -or !($bytecode -match 'getNonEquipmentItems')){
       throw "Unsupported material lookup method for $($p.id)"
    }
    foreach($needle in @('getSlotWithItem','getRequiredItemStackSlot')){
      if(!($bytecode -match $needle)){throw "Missing $needle in $($p.id)"}
    }
    }elseif($Adapter -eq 'fourth'){
      $target='me.aleksilassila.litematica.printer.handler.handlers.Print'
      $bytecode=@(& $javap -p -s -c -cp $upstream $target 2>&1 | ForEach-Object ToString)
      if($LASTEXITCODE -or !($bytecode -match 'private void recordMissingMaterial\(net.minecraft.world.item.Item\[\]\)') -or
          !($bytecode -match 'descriptor: \(\[Lnet/minecraft/world/item/Item;\)V') -or
          @($bytecode -match 'invokevirtual .*recordMissingMaterial:').Count -ne 1 -or
          @($bytecode -match 'invokestatic .*MaterialPreparation\.prepare:').Count -ne 1){
        throw "Unverified normal Print missing-material route for $($p.id)"
      }
    }elseif($Adapter -eq 'k1nse'){
      $target='me.aleksilassila.litematica.printer.handler.handlers.PrintHandler'
      $bytecode=@(& $javap -p -s -c -cp $upstream $target 2>&1 | ForEach-Object ToString)
      $method='';$direct=0
      foreach($line in $bytecode){
        if($line -match '^  (private|protected|public) '){$method=$line}
        if($method -match '\bdoExecute\(net\.minecraft\.core\.BlockPos, java\.util\.concurrent\.atomic\.AtomicReference' -and
            $line -match 'invokestatic .*InventoryUtils\.switchToItems:\(Lnet/minecraft/client/player/LocalPlayer;\[Lnet/minecraft/world/item/Item;\)Z'){
          $direct++
        }
      }
      if($LASTEXITCODE -or $direct -ne 1 -or
          !($bytecode -match '\(Lnet/minecraft/core/BlockPos;Ljava/util/concurrent/atomic/AtomicReference;\)Lme/aleksilassila/litematica/printer/handler/handlers/PrintHandler\$ExecuteOutcome;')){
        throw "Unverified normal K1nse inventory pick in $($p.id)"
      }
    }else{
      $target='me.aleksilassila.litematica.printer.handler.handlers.print.PrintPlacementExecutor'
      $bytecode=@(& $javap -p -s -c -cp $upstream $target 2>&1 | ForEach-Object ToString)
      if($LASTEXITCODE -or
         !($bytecode -match '\bexecute\(me\.aleksilassila\.litematica\.printer\.printer\.SchematicBlockContext, me\.aleksilassila\.litematica\.printer\.printer\.action\.Action, me\.aleksilassila\.litematica\.printer\.handler\.handlers\.print\.PrintTaskAction\)') -or
         @($bytecode -match 'invokestatic .*InventoryUtils\.switchToItems:\(Lnet/minecraft/client/player/LocalPlayer;\[Lnet/minecraft/world/item/Item;\)Z').Count -ne 1){
        throw "Unverified normal JohnMuyuan inventory pick in $($p.id)"
      }
    }
    $versions+=('='+$p.version)
    [IO.File]::WriteAllLines("$work\$($p.id)-Guide.javap.txt",[string[]]$bytecode)
    [pscustomobject]@{id=$p.id; name=$p.title; version=$p.version; date=$p.date; artifact=$upstream; depends=$mf.depends}
  })
  # Compile against each verified printer. Identical sources and Minecraft/Fabric API target per artifact.
    $files=@(Get-ChildItem 'client/src/main/java' -Recurse -File -Filter '*.java' | Sort-Object FullName)
  if($Adapter -ne 'sakura'){
    $files=@($files | Where-Object Name -ne 'MaterialLookup.java')+@(Get-ChildItem ("client-adapters/"+$Adapter+"/src/main/java") -Recurse -File -Filter '*.java')
  }
  if($mc -eq '26.1' -or $mc.StartsWith('26.1.')){
    $files=@($files | Where-Object Name -ne 'ClientScreenGate.java')+@(Get-ChildItem "client-apis/pre-26.2/src/main/java" -Recurse -File -Filter '*.java')
  }
  $cpBase=@($game,$loader,$mixin)+$inner+@($types.FullName)
  if($Adapter -in @('john','k1nse')){ $cpBase=@($cpBase)+$extras }
  foreach($audit in $audits){
    $cp=($cpBase+@($audit.artifact)) -join ';'
    function Q([string]$s){'"'+$s.Replace('\','/')+'"'}
    $argsPath="$work\javac.args"
    [IO.File]::WriteAllLines($argsPath,(@('--release','25','-proc:none','-encoding','UTF-8','-classpath',(Q $cp),'-d',(Q $classes))+@($files|ForEach-Object {Q $_.FullName})))
    $compile=@(& $javac "@$argsPath" 2>&1 | ForEach-Object ToString)
    if($LASTEXITCODE){throw ("Compilation against "+$audit.id+": "+($compile -join " "))}
  }
  $mixinPath='client/src/main/resources/dogbackpacks_printer_companion.mixins.json'
  $mixinConfig=Get-Content $mixinPath -Raw | ConvertFrom-Json -AsHashtable
  if($Adapter -eq 'fourth'){$mixinConfig.client=@('FourthMaterialLookup')}
  if($Adapter -eq 'k1nse'){$mixinConfig.client=@('K1nseMaterialLookup')}
  if($Adapter -eq 'john'){$mixinConfig.client=@('JohnMaterialLookup')}
  [IO.File]::WriteAllText("$classes\dogbackpacks_printer_companion.mixins.json",($mixinConfig|ConvertTo-Json -Depth 8))
  $mf=Get-Content 'client/src/main/resources/fabric.mod.json' -Raw | ConvertFrom-Json -AsHashtable
  $mf.version='0.2.2'
  $mf.depends.minecraft='='+$mc
    $null=$mf.depends.Remove('litematica_printer')
  $mf.depends[$printerMod]=@($versions | Sort-Object -Unique)
  [IO.File]::WriteAllText("$classes\fabric.mod.json",($mf|ConvertTo-Json -Depth 9))
  $name="DogBackpacks-Printer-Companion-0.2.2-mc$mc-$Adapter.jar"
  $artifact=Join-Path $dist $name
  & $jar "-J-Djava.io.tmpdir=$buildRoot" --create "--file=$artifact" "--date=2026-12-23T00:00:00Z" -C $classes .
  if($LASTEXITCODE){throw 'Jar packaging failed'}
  $entries=@(& $jar --list "--file=$artifact")
  if($LASTEXITCODE -or ($entries|Where-Object {$_ -match '\.class$' -and $_ -notmatch '^work/jzrxh/dogbackpacks/printer/'})){throw 'Unexpected bundled classes'}
  $hash=(Get-FileHash -LiteralPath $artifact).Hash
  [IO.File]::WriteAllText("$artifact.sha256","$hash  $name"+[Environment]::NewLine)
  [pscustomobject]@{game=$mc; status='offline-compiled'; api=$meta.api.version; artifact=$name; sha256=$hash; upstream=$audits}
 }catch{[pscustomobject]@{game=$mc;status='not-built';reason=$_.Exception.Message}}
})
$report=Join-Path $buildRoot ('results-'+[guid]::NewGuid().ToString('N')+'.json')
[IO.File]::WriteAllText($report,($summary|ConvertTo-Json -Depth 10))
$summary|Select-Object game,status,api,artifact,sha256,reason|ConvertTo-Json
if($summary.status -contains 'not-built'){exit 1}




