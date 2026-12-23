param([string]$InputJar=(Join-Path $PSScriptRoot '..\locked-inputs\DogBackpacks-0.128-local-baseline.jar'),[string]$OutputJar=(Join-Path $PSScriptRoot '..\artifacts\DogBackpacks-1.0-PUBLIC-TEST-LOCAL-ONLY.jar'))
$ErrorActionPreference='Stop'
Add-Type -AssemblyName System.IO.Compression.FileSystem
$expected='7389A9C74CE746FF6D9C10D679387C221FCAB9829F2B011A3FEF3664DF5B0934'
if((Get-FileHash -LiteralPath $InputJar).Hash -ne $expected){throw 'Expected the exact verified .128 local baseline without any .129 change'}
$out=[IO.Path]::GetFullPath($OutputJar);$src=(Resolve-Path -LiteralPath $InputJar).Path
if($out -ieq $src -or (Test-Path -LiteralPath $out)){throw 'Output must be a new local candidate file'}
[void][IO.Directory]::CreateDirectory((Split-Path -Parent $out))
$origin=[IO.Compression.ZipFile]::OpenRead($src)
try{
 $dest=[IO.Compression.ZipFile]::Open($out,[IO.Compression.ZipArchiveMode]::Create)
 try{
  $set=[Collections.Generic.HashSet[string]]::new([StringComparer]::Ordinal)
  foreach($e in $origin.Entries|Sort-Object FullName -CaseSensitive){
   if(!$set.Add($e.FullName) -or $e.FullName -match '(^/|\\|(^|/)\.\.(/|$)|^META-INF/[^/]+\.(SF|RSA|DSA|EC)$)'){throw 'Unexpected zip entry'}
   $n=$dest.CreateEntry($e.FullName,[IO.Compression.CompressionLevel]::Optimal)
   $n.LastWriteTime=[DateTimeOffset]::Parse('2026-12-23T00:00:00Z')
   $s=$e.Open();$t=$n.Open()
   try{
    if($e.FullName -ceq 'plugin.yml'){
     $r=[IO.StreamReader]::new($s);try{$y=$r.ReadToEnd()}finally{$r.Dispose()}
     $rx='(?m)^version:[^\r\n]*'
     if([regex]::Matches($y,$rx).Count -ne 1){throw 'Expected a single version key'}
     $buf=[Text.Encoding]::UTF8.GetBytes([regex]::Replace($y,$rx,"version: '1.0'"));$t.Write($buf,0,$buf.Length)
    }else{$s.CopyTo($t)}
   }finally{$s.Dispose();$t.Dispose()}
  }
  if(!$set.Contains('plugin.yml')){throw 'No plugin.yml'}
 }finally{$dest.Dispose()}
}finally{$origin.Dispose()}
function All-Hashes($f){
 $z=[IO.Compression.ZipFile]::OpenRead($f);$m=[Collections.Generic.Dictionary[string,string]]::new([StringComparer]::Ordinal)
 try{foreach($e in $z.Entries){$s=$e.Open();try{$m.Add($e.FullName,[Convert]::ToHexString([Security.Cryptography.SHA256]::HashData($s)))}finally{$s.Dispose()}};return $m}finally{$z.Dispose()}
}
$a=All-Hashes $src;$b=All-Hashes $out
$changes=@(@($a.Keys)+@($b.Keys)|Sort-Object -Unique -CaseSensitive|Where-Object {!$a.ContainsKey($_) -or !$b.ContainsKey($_) -or $a[$_] -cne $b[$_]})
if($changes.Count -ne 1 -or $changes[0] -cne 'plugin.yml'){throw "Not a version-only change: $($changes -join ',')"}
$z=[IO.Compression.ZipFile]::OpenRead($out)
try{$r=[IO.StreamReader]::new($z.GetEntry('plugin.yml').Open());try{if($r.ReadToEnd() -notmatch "(?m)^version: '1\.0'\s*$"){throw 'Wrong version'}}finally{$r.Dispose()}}finally{$z.Dispose()}
"VERSION_ONLY_PASS entries=$($b.Count) changed=plugin.yml version=1.0";Get-FileHash -LiteralPath $out
