<#
.SYNOPSIS
Compila de forma reproducible Stockfish 19 NNUE y Rodent IV 0.33 para Android
(arm64-v8a, armeabi-v7a y x86_64) con alineación ELF de 16 KiB en ABIs de 64 bits.

.DESCRIPTION
- Stockfish 19 (GPLv3): fuentes oficiales sin modificar (tag sf_19, commit edb0d9db6731067ec50ce619ff372b463bc4dd5d)
  compiladas con -DNNUE_EMBEDDING_OFF y red NNUE oficial compartida nn-1a298aa575a0.nnue
  en app/src/main/assets/nnue/ (sin duplicar la red de 93.95 MiB por ABI).
- Rodent IV 0.33 (GPLv3): fuentes oficiales sin modificar compiladas con -DANDROID -DNO_MM_POPCNT.
- Todos los binarios 64-bit (arm64-v8a y x86_64) se enlazan con -Wl,-z,max-page-size=16384
  y -Wl,-z,common-page-size=16384 y se verifican mediante inspección ELF PT_LOAD.
#>
param(
    [string]$NdkPath = "C:\Users\Gian\AppData\Local\Android\Sdk\ndk\26.3.11579264",
    [string]$StockfishSrc = "",
    [string]$RodentSrc = "",
    [string]$RepoRoot = "",
    [switch]$OnlyRodent,
    [switch]$OnlyStockfish
)

$ErrorActionPreference = "Stop"
if (-not $RepoRoot) { $RepoRoot = (Resolve-Path "$PSScriptRoot\..").Path }
if (-not $StockfishSrc) { $StockfishSrc = Join-Path $RepoRoot "build\native-src\stockfish-19\src" }
if (-not $RodentSrc) { $RodentSrc = "E:\Proyectos\ChessVoice-AUT08\build\aut08-lab\rodent" }

$ndkBin = Join-Path $NdkPath "toolchains\llvm\prebuilt\windows-x86_64\bin"
if (-not (Test-Path "$ndkBin\clang++.exe")) {
    throw "Android NDK clang++ no encontrado en: $ndkBin"
}

$jniRoot = Join-Path $RepoRoot "app\src\main\jniLibs"
$stripExe = Join-Path $ndkBin "llvm-strip.exe"

function Build-Rodent {
    Write-Host "=== Compilando Rodent IV 0.33 (GPLv3, fuentes sin modificar) ==="
    $allCpps = Get-ChildItem $RodentSrc -Filter "*.cpp" | ForEach-Object { $_.FullName }
    $targets = @(
        @{ abi = "arm64-v8a";   cc = "aarch64-linux-android26-clang++.cmd"; flags = @("-O3", "-std=c++14", "-DNDEBUG", "-DANDROID", "-DNO_MM_POPCNT", "-fPIE", "-pie", "-static-libstdc++", "-Wl,-z,max-page-size=16384", "-Wl,-z,common-page-size=16384") },
        @{ abi = "armeabi-v7a"; cc = "armv7a-linux-androideabi26-clang++.cmd"; flags = @("-O3", "-std=c++14", "-DNDEBUG", "-DANDROID", "-DNO_MM_POPCNT", "-fPIE", "-pie", "-static-libstdc++") },
        @{ abi = "x86_64";      cc = "x86_64-linux-android26-clang++.cmd"; flags = @("-O3", "-std=c++14", "-DNDEBUG", "-DANDROID", "-DNO_MM_POPCNT", "-fPIE", "-pie", "-static-libstdc++", "-Wl,-z,max-page-size=16384", "-Wl,-z,common-page-size=16384") }
    )
    foreach ($t in $targets) {
        $outDir = Join-Path $jniRoot $t.abi
        New-Item -ItemType Directory -Force -Path $outDir | Out-Null
        $outBin = Join-Path $outDir "librodent.so"
        Write-Host "  [Rodent IV] $($t.abi)..."
        & (Join-Path $ndkBin $t.cc) @($t.flags) $allCpps -o $outBin
        if ($LASTEXITCODE -ne 0) { throw "Error compilando Rodent IV para $($t.abi)" }
        & $stripExe --strip-all $outBin
        if ($LASTEXITCODE -ne 0) { throw "Error haciendo strip a Rodent IV $($t.abi)" }
        $sha = (Get-FileHash $outBin -Algorithm SHA256).Hash.ToLower()
        Write-Host "  OK $outBin ($(Get-Item $outBin | ForEach-Object Length) bytes) SHA256=$sha"
    }
}

function Build-Stockfish {
    Write-Host "=== Compilando Stockfish 19 NNUE (GPLv3, tag sf_19, -DNNUE_EMBEDDING_OFF, 16 KiB) ==="
    $nnFile = Join-Path $StockfishSrc "nn-1a298aa575a0.nnue"
    if (-not (Test-Path $nnFile)) { throw "Falta red NNUE oficial de Stockfish 19: $nnFile" }
    $nnSha = (Get-FileHash $nnFile -Algorithm SHA256).Hash.ToLower()
    if (-not $nnSha.StartsWith("1a298aa575a0")) { throw "Hash NNUE invalido: $nnSha" }

    $nnueAssetDir = Join-Path $RepoRoot "app\src\main\assets\nnue"
    New-Item -ItemType Directory -Force -Path $nnueAssetDir | Out-Null
    $nnueAssetDst = Join-Path $nnueAssetDir "nn-1a298aa575a0.nnue"
    Copy-Item -Force $nnFile $nnueAssetDst
    Write-Host "  OK NNUE compartida -> $nnueAssetDst ($(Get-Item $nnueAssetDst | ForEach-Object Length) bytes) SHA256=$nnSha"

    $srcs = @(
        "attacks.cpp", "benchmark.cpp", "bitboard.cpp", "evaluate.cpp", "main.cpp",
        "misc.cpp", "movegen.cpp", "movepick.cpp", "position.cpp",
        "search.cpp", "thread.cpp", "timeman.cpp", "tt.cpp", "uci.cpp", "ucioption.cpp", "tune.cpp",
        "syzygy/tbprobe.cpp", "nnue/nnue_accumulator.cpp", "nnue/nnue_misc.cpp", "nnue/network.cpp",
        "nnue/features/half_ka_v2_hm.cpp", "nnue/features/full_threats.cpp", "nnue/features/pp_3wide.cpp",
        "engine.cpp", "score.cpp", "memory.cpp"
    )

    $commonCxx = @("-O3", "-std=c++17", "-DNDEBUG", "-DUSE_PTHREADS", "-DNNUE_EMBEDDING_OFF", "-fno-exceptions", "-stdlib=libc++", "-fPIE")
    $commonLd  = @("-static-libstdc++", "-pie", "-lm", "-latomic")

    $targets = @(
        @{
            abi = "arm64-v8a"
            cc  = "aarch64-linux-android26-clang++.cmd"
            cxx = @("-DIS_64BIT", "-DUSE_POPCNT", "-DUSE_NEON=8")
            ld  = @("-Wl,-z,max-page-size=16384", "-Wl,-z,common-page-size=16384")
        },
        @{
            abi = "armeabi-v7a"
            cc  = "armv7a-linux-androideabi26-clang++.cmd"
            cxx = @("-mthumb", "-march=armv7-a", "-mfloat-abi=softfp", "-mfpu=neon", "-DUSE_POPCNT", "-DUSE_NEON=7")
            ld  = @()
        },
        @{
            abi = "x86_64"
            cc  = "x86_64-linux-android26-clang++.cmd"
            cxx = @("-DIS_64BIT", "-msse", "-msse2", "-mssse3", "-msse4.1", "-mpopcnt", "-DUSE_SSE2", "-DUSE_SSSE3", "-DUSE_SSE41", "-DUSE_POPCNT")
            ld  = @("-Wl,-z,max-page-size=16384", "-Wl,-z,common-page-size=16384")
        }
    )

    Push-Location $StockfishSrc
    try {
        foreach ($t in $targets) {
            $outDir = Join-Path $jniRoot $t.abi
            New-Item -ItemType Directory -Force -Path $outDir | Out-Null
            $outBin = Join-Path $outDir "libstockfish.so"
            Write-Host "  [Stockfish 19] $($t.abi)..."
            $argsList = $commonCxx + $t.cxx + $srcs + $commonLd + $t.ld + @("-o", $outBin)
            & (Join-Path $ndkBin $t.cc) @argsList
            if ($LASTEXITCODE -ne 0) { throw "Error compilando Stockfish 19 para $($t.abi)" }
            & $stripExe --strip-all $outBin
            if ($LASTEXITCODE -ne 0) { throw "Error haciendo strip a Stockfish 19 $($t.abi)" }
            $sha = (Get-FileHash $outBin -Algorithm SHA256).Hash.ToLower()
            Write-Host "  OK $outBin ($(Get-Item $outBin | ForEach-Object Length) bytes) SHA256=$sha"
        }
    } finally {
        Pop-Location
    }
}

if (-not $OnlyStockfish) { Build-Rodent }
if (-not $OnlyRodent) { Build-Stockfish }

Write-Host "=== Verificando alineación ELF PT_LOAD ==="
python -B -c @"
import pathlib, sys
root = pathlib.Path(r'$jniRoot')
failed = False
for abi in ['arm64-v8a', 'armeabi-v7a', 'x86_64']:
    for lib in ['libstockfish.so', 'librodent.so']:
        p = root / abi / lib
        if not p.exists(): continue
        d = p.read_bytes()
        cls = d[4]
        if cls == 2:
            e_phoff = int.from_bytes(d[32:40], 'little')
            e_phentsize = int.from_bytes(d[54:56], 'little')
            e_phnum = int.from_bytes(d[56:58], 'little')
            aligns = [int.from_bytes(d[e_phoff+i*e_phentsize+48:e_phoff+i*e_phentsize+56], 'little')
                      for i in range(e_phnum)
                      if int.from_bytes(d[e_phoff+i*e_phentsize:e_phoff+i*e_phentsize+4], 'little') == 1]
            ok = all(a >= 16384 for a in aligns) and len(aligns) > 0
            if not ok: failed = True
            print(f'{abi:12s} {lib:16s} 64-bit size={len(d):10,d} PT_LOAD p_align={aligns} OK_16K={ok}')
        else:
            e_phoff = int.from_bytes(d[28:32], 'little')
            e_phentsize = int.from_bytes(d[42:44], 'little')
            e_phnum = int.from_bytes(d[44:46], 'little')
            aligns = [int.from_bytes(d[e_phoff+i*e_phentsize+28:e_phoff+i*e_phentsize+32], 'little')
                      for i in range(e_phnum)
                      if int.from_bytes(d[e_phoff+i*e_phentsize:e_phoff+i*e_phentsize+4], 'little') == 1]
            print(f'{abi:12s} {lib:16s} 32-bit size={len(d):10,d} PT_LOAD p_align={aligns}')
sys.exit(1 if failed else 0)
"@
if ($LASTEXITCODE -ne 0) { throw "Falló verificación ELF 16 KiB" }
