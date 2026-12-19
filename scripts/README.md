# Scripts de automação do sXtream

| Script | O que faz | Exemplo |
| --- | --- | --- |
| `build.ps1` | Roda `verificarTudo` (testes, APK debug e compilação Desktop) | `.\scripts\build.ps1` |
| `install-adb.ps1` | Gera e instala o APK debug no aparelho conectado | `.\scripts\install-adb.ps1 -Serial RX8TA06NC3W` |
| `release.ps1` | Com árvore limpa e commit no remoto: testes, APK release assinado com a chave do projeto (`SXTREAM_*` do `C:\dev\.env`), conferência da assinatura e Release no GitHub com a tag no commit | `.\scripts\release.ps1 -Version 1.0.3` |
| `generate-icons.py` | Regera os ícones `sTv` (Android/Desktop) e o banner `sXtream` (TV) | `python .\scripts\generate-icons.py` |

O `release.ps1` não altera o `gradle.properties`: ajuste o `versionName`, commite e faça push antes.
