"""Publica uma versão do sXtream: Release `vX.Y.Z` com `sXtream.apk`, `app_manifest.json` e `app_manifest.json.sig`
(ECDSA P-256, chave privada em C:\\dev\\.secrets\\sxtream-manifest-signing.pem). O app confere a assinatura com as
chaves de `config/manifest_public_key.txt` antes de oferecer a atualização. Mesmo método do sFoto.

Uso (na raiz do repositório): python scripts/publicar.py "o que mudou"
Antes: suba versionName em gradle.properties e faça o commit. Só com OK do usuário.
Com --so-gerar faz tudo menos tag, push e Release: deixa os arquivos em build/release para testar.
"""
from __future__ import annotations

import base64
import hashlib
import json
import os
import re
import shutil
import subprocess
import sys
import zipfile
from pathlib import Path

from cryptography.hazmat.primitives import hashes, serialization
from cryptography.hazmat.primitives.asymmetric import ec

from verificar_apk import aapt2, ferramenta, verificar

RAIZ = Path(__file__).resolve().parent.parent
CHAVE = Path(os.environ.get("SXTREAM_MANIFEST_KEY", "C:/dev/.secrets/sxtream-manifest-signing.pem"))
PUBLICAS = RAIZ / "config" / "manifest_public_key.txt"
ENV = Path(os.environ.get("SXTREAM_ENV_FILE", "C:/dev/.env"))
VARIAVEIS = ("SXTREAM_KEYSTORE_FILE", "SXTREAM_KEYSTORE_PASSWORD", "SXTREAM_KEY_ALIAS", "SXTREAM_KEY_PASSWORD")
PACOTE = "com.saile.sxtream"
SAIDA = RAIZ / "build" / "release"


def rodar(cmd: list[str], **kw) -> None:
    print("$", " ".join(cmd), flush=True)
    subprocess.run(cmd, cwd=RAIZ, check=True, **kw)


def git(*args: str) -> str:
    return subprocess.run(["git", *args], cwd=RAIZ, capture_output=True, text=True, check=True).stdout.strip()


def ambiente() -> dict[str, str]:
    """Ambiente do Gradle com as variáveis de assinatura (só as SXTREAM_* são lidas do .env)."""
    env = dict(os.environ)
    env.setdefault("JAVA_HOME", "C:/dev/jdk-17.0.2")
    for linha in ENV.read_text(encoding="utf-8").splitlines():
        m = re.match(r"\s*(SXTREAM_[A-Z_]+)\s*=\s*(.*)$", linha)
        if m and m.group(1) in VARIAVEIS:
            env.setdefault(m.group(1), m.group(2).strip().strip('"'))
    if faltam := [v for v in VARIAVEIS if not env.get(v)]:
        sys.exit(f"faltam em {ENV}: {', '.join(faltam)}")
    return env


def canonico(obj: dict) -> bytes:
    """JSON com chaves em ordem e sem espaços: os bytes assinados são os publicados."""
    return json.dumps(obj, ensure_ascii=False, sort_keys=True, separators=(",", ":")).encode("utf-8")


def assinar(corpo: bytes) -> str:
    if not CHAVE.exists():
        sys.exit(f"chave de publicação ausente: {CHAVE} (restaure o backup; NÃO gere outra)")
    privada = serialization.load_pem_private_key(CHAVE.read_bytes(), password=None)
    publica = base64.b64encode(privada.public_key().public_bytes(
        serialization.Encoding.DER, serialization.PublicFormat.SubjectPublicKeyInfo)).decode()
    if publica not in (l.strip() for l in PUBLICAS.read_text(encoding="utf-8").splitlines()):
        sys.exit(f"{CHAVE} não corresponde a nenhuma chave de {PUBLICAS}; publicação abortada")
    assinatura = privada.sign(corpo, ec.ECDSA(hashes.SHA256()))
    privada.public_key().verify(assinatura, corpo, ec.ECDSA(hashes.SHA256()))  # confere como o app confere
    return base64.b64encode(assinatura).decode()


def main() -> None:
    sys.stdout.reconfigure(encoding="utf-8")
    so_gerar = "--so-gerar" in sys.argv
    notas = next((a for a in sys.argv[1:] if not a.startswith("--")), "")
    if not so_gerar:
        if git("status", "--porcelain"):
            sys.exit("há mudanças sem commit")
        if git("branch", "--show-current") != "main":
            sys.exit("publique a partir da main")

    gradlew = str(RAIZ / ("gradlew.bat" if os.name == "nt" else "gradlew"))
    rodar([gradlew, "-q", "verificarTudo", ":apps:android:assembleRelease"], env=ambiente())
    apk = RAIZ / "apps/android/build/outputs/apk/release/android-release.apk"
    if not apk.exists():
        sys.exit("sem android-release.apk assinado")

    m = re.search(r"package: name='([^']+)' versionCode='(\d+)' versionName='([^']+)'", aapt2("badging", str(apk)))
    if not m or m.group(1) != PACOTE:
        sys.exit("APK inválido")
    certificado = subprocess.run([ferramenta("apksigner"), "verify", "--print-certs", str(apk)], capture_output=True, text=True)
    if certificado.returncode != 0 or "CN=Android Debug" in certificado.stdout:
        sys.exit("o APK não está assinado com a chave de release")
    with zipfile.ZipFile(apk) as zf:
        if zf.testzip():
            sys.exit("APK corrompido")
    if problemas := verificar(apk):
        sys.exit("ícone ou banner com problema:\n- " + "\n- ".join(problemas))

    versao, tag = m.group(3), f"v{m.group(3)}"
    dados = {"package": PACOTE, "versionCode": int(m.group(2)), "versionName": versao,
             "size": apk.stat().st_size, "sha256": hashlib.sha256(apk.read_bytes()).hexdigest()}
    corpo = canonico(dados)
    assinatura = assinar(corpo)
    if SAIDA.exists():
        shutil.rmtree(SAIDA)
    SAIDA.mkdir(parents=True)
    shutil.copyfile(apk, SAIDA / "sXtream.apk")  # nome fixo: o app baixa releases/download/vX.Y.Z/sXtream.apk
    (SAIDA / "app_manifest.json").write_bytes(corpo)
    (SAIDA / "app_manifest.json.sig").write_text(assinatura, encoding="ascii")
    print(f"Gerado sXtream {versao} (versionCode {dados['versionCode']}) em {SAIDA}")
    if so_gerar:
        return

    if git("ls-remote", "--tags", "origin", f"refs/tags/{tag}") or git("tag", "--list", tag):
        sys.exit(f"a tag {tag} já existe: suba a versão")
    rodar(["git", "tag", "-a", tag, "-m", f"sXtream {versao} (sha256 {dados['sha256'][:12]})"])
    rodar(["git", "push", "origin", "main", f"refs/tags/{tag}"])
    texto = (notas + "\n\n" if notas else "") + (
        "Um APK para TV box, Android TV, Fire Stick, celular e tablet. Quem já tem a 1.1.0 ou mais nova recebe o aviso "
        f"no próprio app.\n\nSHA-256: {dados['sha256']}")
    rodar(["gh", "release", "create", tag, *(str(SAIDA / n) for n in ("sXtream.apk", "app_manifest.json", "app_manifest.json.sig")),
           "--verify-tag", "--latest", "--title", f"sXtream {versao}", "--notes", texto])
    print(f"Publicado sXtream {versao}.")


if __name__ == "__main__":
    main()
