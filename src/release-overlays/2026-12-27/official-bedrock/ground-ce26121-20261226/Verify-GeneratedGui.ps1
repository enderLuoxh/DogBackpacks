param([Parameter(Mandatory)][string]$CeData)
$ErrorActionPreference='Stop'
[Console]::OutputEncoding=[Text.Encoding]::UTF8
$a='D:\project\CE-audit-b1357-261201'
$r='D:\project\PaperGeyserSurvival'
$ce=[IO.Compression.ZipFile]::OpenRead((Resolve-Path -LiteralPath $CeData).Path)
function J($z,$p){$entry=$z.GetEntry($p);if(!$entry){throw "missing $p"};$rd=[IO.StreamReader]::new($entry.Open());try{ $rd.ReadToEnd()|ConvertFrom-Json -AsHashtable }finally{$rd.Dispose()}}
try{
 $meta=J $ce 'craftengine/fonts.json'
 if($meta.version -ne 3){throw 'the GUI candidate must be fresh CE 26.12 format'}
 $imgs=$meta.gui_images['dogbackpacks:gui'];if($imgs.Count -ne 718){throw "missing active CE image range: $($imgs.Count)"}
 $t=J $ce 'craftengine/title.json';if(!$t.pocket_classic_menus){throw 'Pocket prescribed classic texture layout is not active'}
 $zip=$ce.GetEntry('client.mcpack');$io=$zip.Open();$m=[IO.MemoryStream]::new()
 try{$io.CopyTo($m)}finally{$io.Dispose()}
 $actual=[Convert]::ToHexString([Security.Cryptography.SHA256]::HashData($m.ToArray()))
 $rd=[IO.StreamReader]::new($ce.GetEntry('craftengine/client.sha256').Open())
 try{$expected=$rd.ReadToEnd().Trim()}finally{$rd.Dispose()}
 if($actual -ne $expected -or $actual -eq '8D0E9BC1A3275F6E38BB198711A1324206F6F051FFCC11BE68EAF6FB2ECC0879'){throw 'current UI-less or mismatched payload'}
 $pack=[IO.Compression.ZipArchive]::new($m)
 try{
  $root=J $pack 'manifest.json'
  if(!$root.header.uuid -or !$root.header.version){throw 'missing manifest ID/version'}
  if(!((J $pack 'ui/_ui_defs.json').ui_defs -contains 'ui/ce/menus.json') -or !$pack.GetEntry('ui/ce/menus.json') -or !$pack.GetEntry('ui/chest_screen.json')){throw 'CE official menu layout missing'}
  for($cp=0xe800;$cp -le 0xeacd;$cp++){
   $k=$cp.ToString('x');$encoded=[string]$imgs[$k]
   if($encoded -notmatch '^[0-9]{15}[0-9a-z]+$'){throw "invalid CE26.12 compact image map: $k"}
   $id=$encoded.Substring(15)
   if(!$pack.GetEntry("textures/ce_gui_glyphs/$id.png")){throw "missing official CE image $k -> $id"}
  }
 }finally{$pack.Dispose()}
}finally{$ce.Dispose()}
$libs=Get-ChildItem -LiteralPath "$r\libraries\it\unimi\dsi\fastutil","$r\libraries\org\ow2\asm","$r\libraries\io\netty" -Recurse -Filter '*.jar' -File|select -Expand FullName
& D:\Java\25\bin\java '-Dstdout.encoding=UTF-8' -cp ("$a\upstream1352.bin;$a\craft-engine-geyser-extension-26.12.1.jar;"+($libs -join ';')) "$PSScriptRoot\CheckMenu.java" $CeData
if($LASTEXITCODE){throw 'CE real menu encoder rejected generated data'}
"client GUI SHA256=$actual"
