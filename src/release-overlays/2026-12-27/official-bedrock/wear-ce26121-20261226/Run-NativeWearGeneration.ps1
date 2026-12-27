param([Parameter(Mandatory)][string]$RunDir)
$ErrorActionPreference='Stop'
$Server='D:\project\PaperGeyserSurvival'
if(![IO.Path]::GetFullPath($RunDir).StartsWith('D:\project\DogBackpacks-OfficialOnly-Astra62-20261226\local-acceptance\',[StringComparison]::OrdinalIgnoreCase)){throw 'wrong control directory'}
if(Get-NetTCPConnection -LocalPort 25565 -State Listen -ErrorAction SilentlyContinue){throw 'existing test PID owns 25565'}
$state=Join-Path $Server 'plugins\DogBackpacks\data\strict-dye-settings-local-20261226113344272'
$db=Join-Path $state 'menu-journal.sqlite'
if(!(Test-Path -LiteralPath $state -PathType Container) -or !(Test-Path -LiteralPath $db -PathType Leaf)){throw 'Existing DogBackpacks authority not found; no replacement DB is allowed'}
if((Get-Item -LiteralPath $state -Force).Attributes -band [IO.FileAttributes]::ReparsePoint){throw 'Refusing redirected DogBackpacks authority'}
$i=[Diagnostics.ProcessStartInfo]::new()
$i.FileName='D:\Java\25\bin\java.exe';$i.WorkingDirectory=$Server
$i.UseShellExecute=$false;$i.CreateNoWindow=$true
$i.RedirectStandardInput=$true;$i.RedirectStandardOutput=$true;$i.RedirectStandardError=$true
foreach($arg in @('-Dpaper.playerconnection.keepalive=120',('-Ddogbackpacks.offline.journal=' + $state),'-Xms6G','-Xmx6G','-jar','paper.jar','--nogui','-p','25666')){$i.ArgumentList.Add($arg)}
$p=[Diagnostics.Process]::Start($i)
$out=[IO.File]::Create("$RunDir\stdout.log");$err=[IO.File]::Create("$RunDir\stderr.log")
$o=$p.StandardOutput.BaseStream.CopyToAsync($out);$e=$p.StandardError.BaseStream.CopyToAsync($err)
[IO.File]::WriteAllText("$RunDir\java.pid",[string]$p.Id)
$sent=[Collections.Generic.HashSet[string]]::new()
try{
 while(!$p.WaitForExit(500)){
  foreach($name in @('01-reload.request','02-generate.request','03-list.request','90-stop.request')){
   if($sent.Contains($name) -or !(Test-Path -LiteralPath "$RunDir\$name")){continue}
   $line=switch($name){'01-reload.request'{'ce reload config'}'02-generate.request'{'ce workflow candidate26-12-1'}'03-list.request'{'list'}'90-stop.request'{'stop'}}
   $p.StandardInput.WriteLine($line);$p.StandardInput.Flush();$sent.Add($name)|Out-Null
   Add-Content -LiteralPath "$RunDir\sent.log" -Value "$(Get-Date -Format o) $line"
   if($name -eq '90-stop.request'){break}
  }
 }
 $o.GetAwaiter().GetResult();$e.GetAwaiter().GetResult()
}finally{$out.Dispose();$err.Dispose()}
[IO.File]::WriteAllText("$RunDir\exited.txt","$(Get-Date -Format o) exit=$($p.ExitCode)")
