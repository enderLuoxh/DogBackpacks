param()
$ErrorActionPreference='Stop'
$root=$PSScriptRoot
$old='D:\project\PaperGeyserSurvival\plugins\CraftEngine\cache\hosted\dogbackpacks-local\resource_pack.zip'
$new='D:\project\DogBackpacks-OfficialOnly-Astra62-20261226\local-acceptance\fresh-generated\resource_pack.zip'
if((Get-FileHash -LiteralPath $old).Hash -ne 'ECE18543DD787A2A1E1EBD574EB6655DEFF2479D91E7C18FDB0781E7147F7134'){throw 'historical self-authored UI source mismatch'}
if((Get-FileHash -LiteralPath $new).Hash -ne '3BB466E68C4B6A2836388CAE7161806633E6012B8433BCBE69EB4CE10AA379C5'){throw 'fresh CE base mismatch'}
$base=[IO.Compression.ZipFile]::OpenRead($new);$source=[IO.Compression.ZipFile]::OpenRead($old)
$copyDir="$root\ce-input\plugins\CraftEngine\resources\dogbackpacks\resourcepack"
$outFile="$root\DogBackpacks-CE26121-Java-GUI.zip"
if(Test-Path -LiteralPath $outFile){throw 'ready ZIP already exists'}
$dest=[IO.Compression.ZipFile]::Open($outFile,[IO.Compression.ZipArchiveMode]::Create)
function Text($zip,$name){$s=[IO.StreamReader]::new($zip.GetEntry($name).Open());try{$s.ReadToEnd()}finally{$s.Dispose()}}
function Clone-Entry($entry,$targetArchive){$o=$targetArchive.CreateEntry($entry.FullName,[IO.Compression.CompressionLevel]::Optimal);$o.LastWriteTime=$entry.LastWriteTime;$a=$entry.Open();$b=$o.Open();try{$a.CopyTo($b)}finally{$a.Dispose();$b.Dispose()}}
$assets=@($source.Entries |? FullName -match '^assets/dogbackpacks/(font/gui\.json|lang/(en_us|zh_cn)\.json|textures/gui/(overlay_[0-9]+|range_pickup)\.png)$')
if($assets.Count -ne 16){throw "unexpected asset count $($assets.Count)"}
$font=(Text $source 'assets/dogbackpacks/font/gui.json')|ConvertFrom-Json -AsHashtable
$images=@($font.providers|? type -eq bitmap)
$px=@{}
foreach($img in $images){
 $location=$img.file.Replace('dogbackpacks:','assets/dogbackpacks/textures/')
 if(!$source.GetEntry($location)){throw "texture absent $location"}
 foreach($row in $img.chars){foreach($ch in $row.ToCharArray()){if([int]$ch -ge 0xe800 -and [int]$ch -le 0xeacd){if($px.ContainsKey([int]$ch)){throw 'duplicate active glyph'};$px[[int]$ch]=$location}}}
}
if($px.Count -ne 718 -or $images.Count -ne 13){throw 'atlas rows do not cover all running Paper glyphs'}
foreach($locale in 'en_us','zh_cn'){
 $lang=(Text $source "assets/dogbackpacks/lang/$locale.json")|ConvertFrom-Json -AsHashtable
 for($i=0xe800;$i -le 0xeacd;$i++){
  $key='dogbackpacks.gui.'+$i.ToString('x');
  if([string]$lang[$key] -cne (''+[char]0xf000+[char]$i+[char]0xf001)){throw "$locale wrong mapping $key"}
 }
 if($lang.Keys|? {$_ -notmatch '^dogbackpacks\.gui\.e[0-9a-f]{3}$'}){throw 'unexpected action/other localization keys'}
}
$shift=(Text $base 'assets/minecraft/font/default.json')
foreach($offset in 0xf807,0xf813,0xf810,0xf808){if(!$shift.Contains([string][char]$offset) -and !$shift.Contains(('\u'+$offset.ToString('x')))){throw 'existing CE default stack offset lost'}}
try{
 foreach($e in $base.Entries){if($e.Name){Clone-Entry $e $dest}}
 foreach($e in $assets){
  if($base.GetEntry($e.FullName)){throw "unexpected base collision $($e.FullName)"}
  $path=Join-Path $copyDir $e.FullName
  [IO.Directory]::CreateDirectory([IO.Path]::GetDirectoryName($path))|Out-Null
  [IO.Compression.ZipFileExtensions]::ExtractToFile($e,$path,$false)
  Clone-Entry $e $dest
 }
}finally{$dest.Dispose();$source.Dispose();$base.Dispose()}
$sha=(Get-FileHash -LiteralPath $outFile).Hash
$sha1=(Get-FileHash -LiteralPath $outFile -Algorithm SHA1).Hash
"SHA256 $sha";"SHA1   $sha1";"Verified: 718 active glyphs for each Java locale, 12 atlas pages and 1 icon, 16 files, zero overrides in official fresh Java base."
