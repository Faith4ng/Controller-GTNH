# Build the E2 Triton probe on Windows (mirrors build.sh; WSL cannot see the USB device).
#
#   .\build.ps1            build both baselines -> triton-probe.jar
#   .\build.ps1 run        build + --selftest (no hardware)
#   .\build.ps1 list       build + list 28DE devices
#   .\build.ps1 probe -Seconds 20 -Raw
#   .\build.ps1 probe -Imu -Print state -RawLimit 0
#   .\build.ps1 probe -RumbleDemo          # 5x2s: silence / low-freq / high-freq / both / stop
#   .\build.ps1 probe -Rumble 40000,0      # one shot, left(field)=low freq, right=high freq
param(
    [ValidateSet('build','run','list','probe')] [string]$Cmd = 'build',
    [int]$Seconds = 20,
    [switch]$Raw,
    [switch]$Imu,
    [string]$Transport = 'panama',
    [switch]$RumbleDemo,
    [string]$Rumble = '',
    [switch]$NoLizardOff,
    [int]$RawLimit = -1,
    [string]$Print = '',
    [string]$Path = ''
)
$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot

$lib = 'lib'
$out8 = 'out\java8'
$out22 = 'out\java22'
New-Item -ItemType Directory -Force -Path $lib, $out8, $out22 | Out-Null

function Get-Deps() {
    $dl = @(
        @{ f = "$lib\hid4java-0.8.0.jar"; u = 'https://repo1.maven.org/maven2/org/hid4java/hid4java/0.8.0/hid4java-0.8.0.jar' },
        @{ f = "$lib\jna-5.19.1.jar";     u = 'https://repo1.maven.org/maven2/net/java/dev/jna/jna/5.19.1/jna-5.19.1.jar' }
    )
    foreach ($d in $dl) {
        if (-not (Test-Path $d.f)) {
            "downloading $($d.u)"
            Invoke-WebRequest -Uri $d.u -OutFile $d.f -TimeoutSec 180
        }
    }
}

Get-Deps
Remove-Item -Recurse -Force out -ErrorAction SilentlyContinue
New-Item -ItemType Directory -Force -Path $out8, $out22 | Out-Null

$base = @(
    'src\controllergtnh\probe\Triton.java',
    'src\controllergtnh\probe\Frame.java',
    'src\controllergtnh\probe\Transport.java',
    'src\controllergtnh\probe\Hid4JavaTransport.java',
    'src\controllergtnh\probe\Probe.java'
)
$panama = @(
    'src\controllergtnh\probe\panama\WindowsHidTransport.java',
    'src\controllergtnh\probe\panama\LinuxHidTransport.java'
)

'== baseline A: --release 8'
& javac --release 8 -nowarn "-Xlint:-options" -cp "$lib\hid4java-0.8.0.jar;$lib\jna-5.19.1.jar" -d $out8 @base
if ($LASTEXITCODE -ne 0) { throw "javac (release 8) failed" }

'== baseline B: --release 22'
& javac --release 22 -nowarn -cp "$out8;$lib\hid4java-0.8.0.jar;$lib\jna-5.19.1.jar" -d $out22 @panama
if ($LASTEXITCODE -ne 0) { throw "javac (release 22) failed" }

# Stage the 22+ classes so the standalone jar is a real multi-release jar.
$stage = 'out\stage'
Remove-Item -Recurse -Force $stage -ErrorAction SilentlyContinue
New-Item -ItemType Directory -Force -Path "$stage\META-INF\versions\22" | Out-Null
Copy-Item -Recurse -Force "$out22\*" "$stage\META-INF\versions\22\"

@'
Multi-Release: true
Main-Class: controllergtnh.probe.Probe
'@ | Set-Content -Encoding ASCII out\manifest.txt

& jar --create --file triton-probe.jar --manifest out\manifest.txt -C $out8 . -C $stage .
if ($LASTEXITCODE -ne 0) { throw "jar failed" }
'== built triton-probe.jar'

switch ($Cmd) {
    'build' { }
    'run'   { & java -cp "triton-probe.jar;$lib\*" controllergtnh.probe.Probe --selftest; exit $LASTEXITCODE }
    'list'  { & java '--enable-native-access=ALL-UNNAMED' -cp "triton-probe.jar;$lib\*" controllergtnh.probe.Probe --list }
    'probe' {
        # NB: do not name this $args -- that is a PowerShell automatic variable.
        $javaArgs = @('--enable-native-access=ALL-UNNAMED', '-cp', "triton-probe.jar;$lib\*",
                       'controllergtnh.probe.Probe',
                       "--transport=$Transport", "--seconds=$Seconds")
        if ($Raw)         { $javaArgs += '--raw' }
        if ($Imu)         { $javaArgs += '--imu' }
        if ($NoLizardOff) { $javaArgs += '--no-lizard-off' }
        if ($RumbleDemo)  { $javaArgs += '--rumble-demo' }
        if ($Rumble)      { $javaArgs += "--rumble=$Rumble" }
        if ($RawLimit -ge 0) { $javaArgs += "--raw-limit=$RawLimit" }
        if ($Print)       { $javaArgs += "--print=$Print" }
        if ($Path)        { $javaArgs += "--path=$Path" }
        & java @javaArgs
    }
}
