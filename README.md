# sXtream

Player de listas **Xtream Codes** reconstruído do zero em **Kotlin Multiplatform** para **Android** (celular, tablet, TV box, Android TV e Fire Stick no mesmo APK) e **PC (Windows/Linux)** via Compose Multiplatform.

**[Baixar a última versão](https://github.com/Bruno1991/sXtream/releases/latest)** (um APK para todos os aparelhos Android). Da 1.1.0 em diante, o próprio app avisa quando há atualização.

## O que faz
- Canais ao vivo, filmes e séries, com o catálogo salvo no aparelho e atualizado em segundo plano.
- Um cartão por canal, com escolha de qualidade e limite de qualidade e de internet.
- Guia de programação: grade da Claro TV+ ou, se ela falhar, o XMLTV do servidor.
- Até 6 perfis, com perfil infantil, e PIN para conteúdo adulto.
- Favoritos e "continuar de onde parou" por conta e por perfil, sincronizados na rede local com outros aparelhos e com o [add-on do Kodi](https://github.com/Bruno1991/s_Xtream_Addon).
- Backup dos favoritos em arquivo, sem usuário nem senha.

O app não traz canais nem listas: é preciso ter uma conta Xtream Codes. No PC, por enquanto só compilando o código, e com o VLC de 64 bits instalado.

## Como desenvolver e testar

Requisitos: **JDK 17** e **Android SDK** (configure `sdk.dir` em `local.properties`).

```powershell
# Validar tudo (testes common + mock-xtream + build Android Debug + compilação Desktop)
.\gradlew.bat verificarTudo

# Rodar o painel Xtream simulado em http://127.0.0.1:8790 (usuário teste / senha teste123)
.\gradlew.bat :tools:mock-xtream:run

# Abrir o app Desktop (Windows)
.\gradlew.bat :apps:desktop:run

# Gerar APK debug
.\gradlew.bat :apps:android:assembleDebug
```

## Documentação
- [CLAUDE.md](CLAUDE.md): comandos, regras de dependência, segurança e armadilhas.
- [docs/arquitetura.md](docs/arquitetura.md): estrutura de módulos e fluxo de dados.
- [docs/adr/0001-stack-e-versoes.md](docs/adr/0001-stack-e-versoes.md): decisões de versões e build.
