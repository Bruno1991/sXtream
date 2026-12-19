"""Confere no APK pronto o que os launchers de celular, Android TV, TV box e Fire TV leem: ícone, banner e categorias.

Uso: python scripts/verificar_apk.py caminho/do/app.apk   (sai com erro se algo faltar; o publicar.py também chama)
"""
from __future__ import annotations

import os
import re
import struct
import subprocess
import sys
import zipfile
from pathlib import Path

SDK = Path(os.environ.get("ANDROID_HOME", "C:/dev/android-sdk"))
# 160x90 dp em cada densidade (tabela do Google para Android TV)
LARGO = {"mdpi": (160, 90), "hdpi": (240, 135), "xhdpi": (320, 180), "xxhdpi": (480, 270), "xxxhdpi": (640, 360)}


def ferramenta(nome: str) -> str:
    pastas = sorted((SDK / "build-tools").iterdir(), key=lambda p: [int(x) for x in re.findall(r"\d+", p.name)])
    for ext in (".exe", ".bat", ""):
        if (pastas[-1] / (nome + ext)).exists():
            return str(pastas[-1] / (nome + ext))
    sys.exit(f"{nome} não encontrado em {pastas[-1]}")


def aapt2(*args: str) -> str:
    return subprocess.run([ferramenta("aapt2"), "dump", *args], capture_output=True, check=True).stdout.decode("utf-8", "replace")


def recursos(dump: str, nome: str) -> dict[str, str]:
    """Qualificador → arquivo, para um recurso como `drawable/banner`."""
    bloco = re.search(rf"resource 0x\w+ {re.escape(nome)}\s*\n((?:\s+\(.*\n)+)", dump)
    return dict(re.findall(r"\(([^)]*)\) \(file\) (\S+)", bloco.group(1))) if bloco else {}


def png(dados: bytes) -> tuple[int, int, bool]:
    """Largura, altura e se tem transparência (tipos 4 e 6 do PNG)."""
    largura, altura, _, tipo = struct.unpack(">IIBB", dados[16:26])
    return largura, altura, tipo in (4, 6)


def verificar(apk: Path) -> list[str]:
    erros: list[str] = []
    badging = aapt2("badging", str(apk))
    dump = aapt2("resources", str(apk))
    if not re.search(r"^launchable-activity:", badging, re.M):
        erros.append("sem LAUNCHER: não aparece em celular e TV box comum")
    if not re.search(r"^leanback-launchable-activity:.*banner='[^']+'", badging, re.M):
        erros.append("sem LEANBACK_LAUNCHER com banner: não aparece no Android TV")
    if not re.search(r"^application:.*icon='[^']+'.*banner='[^']+'", badging, re.M):
        erros.append("a application não declara ícone e banner")
    for recurso in ("android.hardware.touchscreen", "android.software.leanback", "android.hardware.wifi"):
        if re.search(rf"uses-(implied-)?feature: name='{recurso}'", badging):
            erros.append(f"{recurso} está como obrigatório")

    with zipfile.ZipFile(apk) as zf:
        for nome, prefixo in (("drawable/banner", ""), ("drawable/ic_launcher", "television-")):
            arquivos = recursos(dump, nome)
            for densidade, tamanho in LARGO.items():
                arquivo = arquivos.get(prefixo + densidade)
                if not arquivo:
                    erros.append(f"{nome} sem {prefixo}{densidade}")
                    continue
                largura, altura, transparente = png(zf.read(arquivo))
                if (largura, altura) != tamanho:
                    erros.append(f"{nome} {prefixo}{densidade}: {largura}x{altura}, esperado {tamanho[0]}x{tamanho[1]}")
                if transparente:
                    erros.append(f"{nome} {prefixo}{densidade} com transparência")
        icone = recursos(dump, "drawable/ic_launcher")
        for qualificador in ("anydpi-v26", *LARGO):
            if qualificador not in icone:
                erros.append(f"ícone do celular sem {qualificador}")
    return erros


if __name__ == "__main__":
    sys.stdout.reconfigure(encoding="utf-8")
    problemas = verificar(Path(sys.argv[1]))
    print("\n".join(f"- {p}" for p in problemas) if problemas else "Ícone, banner e categorias de TV conferidos.")
    sys.exit(1 if problemas else 0)
