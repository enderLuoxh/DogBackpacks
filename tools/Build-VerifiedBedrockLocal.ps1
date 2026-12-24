param([Parameter(Mandatory)][string]$JavaHome,[string]$OutputName='bedrock-local-1.0')
$ErrorActionPreference='Stop'
$r=(Resolve-Path -LiteralPath (Join-Path $PSScriptRoot '..')).Path
$src=Join-Path $r 'src';$pin=Join-Path $r 'locked-inputs\current-local-1.0'
if($OutputName -cnotmatch '^[A-Za-z0-9_-]{1,64}$'){throw 'Invalid output name'}
$out=Join-Path "$r\artifacts" $OutputName
if(Test-Path -LiteralPath $out){throw "Build output exists: $out"}
foreach($f in @($src,$pin,"$pin\lib","$r\artifacts")){$i=Get-Item -LiteralPath $f;if($i.FullName -cne $f -or ($i.Attributes -band [IO.FileAttributes]::ReparsePoint)){throw "Unexpected directory $f"}}
foreach($p in @($pin,"$pin\lib")){
 foreach($e in (Get-Content -LiteralPath "$p\sha256.json" -Raw -Encoding utf8|ConvertFrom-Json)){
  if($e.name -cnotmatch '^[A-Za-z0-9_.-]+\.jar$' -or $e.sha256 -cnotmatch '^[A-F0-9]{64}$' -or (Get-FileHash -LiteralPath (Join-Path $p $e.name)).Hash -cne $e.sha256){throw 'Unexpected dependency bytes'}
 }
}
$compiler=Join-Path $JavaHome 'bin\javac.exe'
$version=& $compiler -version;if($LASTEXITCODE -or $version -notmatch '^javac 25(?:\.|$)'){throw 'JDK 25 is required'}
$core=Join-Path $out 'core';$ext=Join-Path $out 'extension'
[void][IO.Directory]::CreateDirectory($core);[void][IO.Directory]::CreateDirectory($ext)
$geyser="$pin\geyser-accepted-r15b.jar";$ordinary="$pin\ordinary-r10-ordered.jar"
$cp=(@($geyser,$ordinary)+@(Get-ChildItem -LiteralPath "$pin\lib" -File -Filter '*.jar'|Sort-Object Name|Select-Object -ExpandProperty FullName)) -join ';'
& $compiler -encoding UTF-8 -cp $cp -d $core "$src\bedrock\java\org\geysermc\geyser\session\WearNative138.java" "$src\bedrock\java\org\geysermc\geyser\inventory\recipe\DogBackpackFusionPreview.java"
if($LASTEXITCODE){throw 'Bridge compile failed'}
& $compiler -encoding UTF-8 -cp "$core;$cp" -d $ext "$src\bedrock-extensions\java\cn\bigblackdog\backpacks\proof\NativeOrdinary140.java"
if($LASTEXITCODE){throw 'Ordinary extension compile failed'}
Add-Type -AssemblyName System.IO.Compression.FileSystem
$contents=Get-Content -LiteralPath "$pin\accepted-runtime-entries.json" -Raw -Encoding utf8|ConvertFrom-Json
foreach($row in @(@($geyser,$core,'Geyser-DogBackpacks-1.0-local.jar','core'),@($ordinary,$ext,'DogBackpacks-Native-Ordinary-1.0-local.jar','ordinary'))){
 $target=Join-Path $out $row[2];$which=$row[3];[IO.File]::Copy($row[0],$target,$false)
 $z=[IO.Compression.ZipFile]::Open($target,[IO.Compression.ZipArchiveMode]::Update)
 try{
  foreach($v in $contents|Where-Object module -ceq $which){
   if($v.entry -cnotmatch '^[A-Za-z0-9_/$]+\.class$'){throw 'Unexpected class path'}
   $class=Join-Path $row[1] $v.entry
   if((Get-FileHash -LiteralPath $class).Hash -cne $v.sha256){throw "Class differs from accepted runtime: $($v.entry)"}
   $prior=$z.GetEntry($v.entry);if($prior){$prior.Delete()};$new=$z.CreateEntry($v.entry,[IO.Compression.CompressionLevel]::Optimal)
   $x=[IO.File]::OpenRead($class);$y=$new.Open();try{$x.CopyTo($y)}finally{$y.Dispose();$x.Dispose()}
  }
 }finally{$z.Dispose()}
 $audit=[IO.Compression.ZipFile]::OpenRead($target)
 try{foreach($v in $contents|Where-Object module -ceq $which){$x=$audit.GetEntry($v.entry).Open();try{$h=[Convert]::ToHexString([Security.Cryptography.SHA256]::HashData($x))}finally{$x.Dispose()};if($h -cne $v.sha256){throw 'Packaged checksum mismatch'}}}finally{$audit.Dispose()}
 Get-FileHash -LiteralPath $target | Select-Object Path,Hash
}
"VERIFIED_SINGLE_SOURCE_REBUILD entries=$($contents.Count) coverage=accepted_bedrock_delta only_local=true"
