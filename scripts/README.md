# Scripts de automação do sXtream

| Script | O que faz | Exemplo |
| --- | --- | --- |
| `build.ps1` | Roda `verificarTudo` (testes, APK debug e compilação Desktop) | `.\scripts\build.ps1` |
| `install-adb.ps1` | Gera e instala o APK debug no aparelho conectado | `.\scripts\install-adb.ps1 -Serial RX8TA06NC3W` |
| `publicar.py` | Com árvore limpa na `main`: testes, APK assinado, manifesto assinado, tag, push e Release (mesmo método do sFoto). `--so-gerar` para antes da tag | `python scripts/publicar.py "o que mudou"` |
| `verificar_apk.py` | Confere no APK o ícone, o banner 16:9 e as categorias de TV; o `publicar.py` já chama | `python scripts/verificar_apk.py app.apk` |
| `generate-icons.py` | Regera os ícones `sTv` (Android/Desktop) e o banner `sXtream` (TV) | `python .\scripts\generate-icons.py` |

O `publicar.py` não altera o `gradle.properties`: ajuste o `versionName` e faça o commit antes.
