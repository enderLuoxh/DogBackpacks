param([string]$Original,[string]$Output)
$ErrorActionPreference='Stop'
if((Get-FileHash -LiteralPath $Original).Hash -ne 'E5A67A267E8C43D93645BDB6C90E242704303B4CC5F3FE8709B11B95B551AA81'){throw 'R10 exact source required'}
function json($z,$k){$f=$z.GetEntry($k);if(!$f){throw $k};$s=[IO.StreamReader]::new($f.Open());try{$s.ReadToEnd() | ConvertFrom-Json -AsHashtable -Depth 90}finally{$s.Dispose()}}
function put($z,$k,$v){$e=$z.CreateEntry($k);$e.LastWriteTime=[DateTimeOffset]'2026-12-24T00:00:00Z';$w=[IO.StreamWriter]::new($e.Open(),[Text.UTF8Encoding]::new($false));try{$w.Write(($v|ConvertTo-Json -Depth 90 -Compress))}finally{$w.Dispose()}}
$src=[IO.Compression.ZipFile]::OpenRead($Original);$f=[IO.File]::Open($Output,[IO.FileMode]::CreateNew);$out=[IO.Compression.ZipArchive]::new($f,[IO.Compression.ZipArchiveMode]::Create)
$count=0
try{
 $manifest='{"format_version":2,"header":{"name":"DogBackpacks ordinary shell visual proof","description":"Local only, old projection retained","uuid":"b1514e8f-f0d7-4660-8473-5c6859c26e61","version":[1,0,0],"min_engine_version":[1,21,0]},"modules":[{"type":"resources","uuid":"c65b46b4-635f-4017-a65f-09885db1e532","version":[1,0,0]}]}'|ConvertFrom-Json -AsHashtable
 put $out 'manifest.json' $manifest
 $r=[ordered]@{}
 $old=(json $src 'render_controllers/dbp/native140.json').render_controllers
 foreach($e in $src.Entries | Where-Object {$_.FullName -like 'attachables/*'}){
    $j=json $src $e.FullName;$d=$j.'minecraft:attachable'.description
    $oldRows=@($d.render_controllers)
    if($oldRows.Count -ne 24 -or $null -eq $d.materials.dyed -or $d.materials.dyed -ne 'entity_alphatest_change_color'){throw 'exact attachable shape or known stock dyed material'}
    $d.render_controllers=@($oldRows[0..20])
    $key=[string](@($oldRows[21].Keys)[0]);if($key -notmatch 'native140_([a-z]+)_0$'){throw 'exact stock key'}
    $tier=$Matches[1]
    $gate=[string]$oldRows[21][$key]
    foreach($l in 0,1,2){
      $controller=$old["controller.render.dogbackpacks.native140_$($tier)_$l"]
      if(!$controller -or $oldRows[21+$l]["controller.render.dogbackpacks.native140_$($tier)_$l"] -cne $gate){throw 'matching R10 tier/slot geometry'}
      $combo=if($l -eq 1){@('stock')}else{@('stock','tint')}
      foreach($variant in $combo){
        $newId="controller.render.dogbackpacks.stable145_$($tier)_$($l)_$variant"
        $shader=[ordered]@{geometry=$controller.geometry; materials=@([ordered]@{'*'='Material.default'});textures=@()}
        $colorKey=if($l -eq 0){'main_rgb140'}else{'trim_rgb140'}
        $val="(context.owning_entity->query.property('dogbackpacks:$colorKey'))"
        $rule=$gate
        if($l -eq 1){$shader.textures=@('Texture.layer1')}
        elseif($variant -eq 'stock'){
          $rule+=" && ($val < 0)"
          $shader.textures=if($l -eq 0){@('Texture.layer0_default')}else{@('Texture.layer2')}
          if($shader.textures -isnot [array]){$shader.textures=@($shader.textures)}
        }else{
          $rule+=" && ($val >= 0)"
          $shader.materials=@([ordered]@{'*'='Material.dyed'})
          $shader.textures=if($l -eq 0){@('Texture.layer0')}else{@('Texture.native140_trim')}
          if($shader.textures -isnot [array]){$shader.textures=@($shader.textures)}
          $shader['color']=[ordered]@{r="math.floor($val / 65536) / 255";g="math.floor(math.mod($val, 65536) / 256) / 255";b="math.mod($val,256) / 255";a=1}
        }
        $d.render_controllers+=,[ordered]@{$newId=$rule};$r[$newId]=$shader
        if(@($shader.textures).Count -ne 1 -or $shader.geometry -ne $controller.geometry){throw 'must retain exact assigned geometry, one static texture'}
        if(($shader|ConvertTo-Json -Compress -Depth 12) -match '\?' -or ($variant -eq 'stock' -and $shader.Contains('color'))){throw 'dynamic selection or stock color forbidden'}
        $count++
      }
    }
    if($d.render_controllers.Count -ne 26){throw 'six old attachables plus five explicit controller paths'}
    put $out $e.FullName $j
 }
 if($count -ne 30){throw 'six complete ordinary tiers'}
 put $out 'render_controllers/dbp/stable145.json' ([ordered]@{format_version='1.8.0';render_controllers=$r})
}finally{$out.Dispose();$f.Dispose();$src.Dispose()}
"R15_STATIC_SELECTION 30 static controllers across six tiers; no dynamic material/texture; color only active in dyed branches; geometry unchanged; real Bedrock retry required."
(Get-FileHash -LiteralPath $Output).Hash
