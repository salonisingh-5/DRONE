param(
  [Parameter(Mandatory=$true)]
  [string]$LogisimJar
)
$ErrorActionPreference = "Stop"
if (-not (Test-Path $LogisimJar)) {
  throw "Logisim jar not found: $LogisimJar"
}
$root = Split-Path -Parent $MyInvocation.MyCommand.Path
$out = Join-Path $root "build_classes"
if (Test-Path $out) { Remove-Item -Recurse -Force $out }
New-Item -ItemType Directory -Path $out | Out-Null

# Extract existing HTML files from current Dashboard.jar so nothing is lost
Add-Type -AssemblyName System.IO.Compression.FileSystem
$dashDir = Join-Path $out "dash"
New-Item -ItemType Directory -Path $dashDir | Out-Null
$zip = [System.IO.Compression.ZipFile]::OpenRead((Join-Path $root "Dashboard.jar"))
foreach ($name in @("dash/index.html", "dash/storm.html")) {
  $entry = $zip.GetEntry($name)
  if ($entry -ne $null) {
    $dest = Join-Path $out $name
    [System.IO.Compression.ZipFileExtensions]::ExtractToFile($entry, $dest, $true)
  }
}
$zip.Dispose()

# Prefer explicit JDK 25 binaries if present (avoids hanging Oracle javapath shim)
$javac = if (Test-Path "C:\Program Files\Java\jdk-25\bin\javac.exe") { "C:\Program Files\Java\jdk-25\bin\javac.exe" } else { "javac" }
$jar   = if (Test-Path "C:\Program Files\Java\jdk-25\bin\jar.exe")   { "C:\Program Files\Java\jdk-25\bin\jar.exe" }   else { "jar" }

# Compile dash/Lib.java targeting Java 21
& $javac --release 21 -cp "$LogisimJar" -d "$out" (Join-Path $root "src\dash\Lib.java")
if ($LASTEXITCODE -ne 0) { throw "javac failed" }

# Create manifest
$mf = Join-Path $out "MANIFEST.MF"
Set-Content -Path $mf -Value "Manifest-Version: 1.0`r`nLibrary-Class: dash.Lib`r`n" -NoNewline

# Package Dashboard.jar
& $jar cfm (Join-Path $root "Dashboard.jar") $mf -C $out dash
if ($LASTEXITCODE -ne 0) { throw "jar failed" }

Remove-Item -Recurse -Force $out
Write-Host "Rebuilt Dashboard.jar successfully."
