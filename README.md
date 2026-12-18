# COLLAPSE BROWSER

Navegador Android nativo (Kotlin + Android System WebView), com identidade visual própria — uma Terra realista que racha e explode em energia azul ao abrir o app e vira a marca ao lado do logotipo "COLLAPSE BROWSER", em preto com azul (modo escuro) ou branco com azul (modo claro), com tema que acompanha o celular (claro ou escuro) — e uma área **Meus apps** preparada para receber suas aplicações web pessoais.

## Funcionalidades

| Área | O que existe |
|---|---|
| Abertura | Animação: a Terra treme, racha com energia azul, explode em pedaços e o planeta explodido voa para o lado do logotipo (pode ser desligada nas Configurações) |
| Barra superior | Estilo Chrome/Firefox: navegando, a barra de endereço em pílula assume o topo (no lugar da marca) com os botões Início, Abas e Menu integrados; ao digitar, ocupa a barra toda. Voltar, avançar, favoritar, compartilhar e atualizar ficam na linha de ações rápidas do menu |
| Tela inicial | Marca no topo esquerdo, campo central de pesquisa/endereço, atalhos (adicionar, editar, remover com toque longo), Meus apps, sites recentes |
| Instalar no celular | *Menu → Instalar no celular* cria um ícone na tela do Android que abre a página (ou o Quadro Infinito) direto no navegador |
| Barra de endereço | Detecta URL × pesquisa, `https://` automático, `http://` para servidores locais (localhost, 192.168.x.x), cadeado/aviso de HTTP, estrela de favorito |
| Navegação | Voltar, avançar, atualizar/parar, início, abas, menu; barra de progresso; redirecionamentos; tela própria de erro com "Tentar novamente" |
| Abas | Várias abas simultâneas, cada uma com seu WebView; alternar, fechar, fechar todas; links `target="_blank"` abrem em nova aba; pop-ups automáticos bloqueados; abas restauradas ao reabrir o app |
| Navegação privada | Abas privadas não salvam histórico, não usam cache para carregar e não são restauradas |
| Histórico e favoritos | Listas com abrir, abrir em nova aba, editar (favoritos) e remover |
| Downloads | Confirmação antes de baixar, DownloadManager do Android (pasta pública Downloads, notificação), lista com progresso ao vivo, abrir e remover arquivos |
| Links externos | `intent://`, `mailto:`, `tel:`, `market:` etc. pedem confirmação e abrem no app certo (com `browser_fallback_url` quando não há app) |
| Mídia e arquivos | Vídeos em tela cheia; envio de documentos e fotos em formulários, com opção de tirar foto ou gravar vídeo na hora |
| Câmera, microfone e localização | Cada site pede, o app pergunta (Permitir / Só desta vez / Bloquear), lembra a decisão e mostra tudo em *Permissões dos sites* |
| Configurações | Página inicial, mecanismo de pesquisa (Google, DuckDuckGo, Bing, Brave, Startpage, Ecosia), tema escuro nas páginas, JavaScript, cookies de terceiros, salvar histórico, restaurar abas, limpar histórico/cookies/cache, gerenciar downloads, navegador padrão, sobre |
| Rotas internas | `collapse://home`, `collapse://apps`, `collapse://history`, `collapse://bookmarks`, `collapse://downloads`, `collapse://settings`, `collapse://about` |

### Segurança

- Erros de certificado SSL **nunca** são ignorados (`handler.cancel()` + tela de bloqueio explicando o motivo).
- Conteúdo misto (HTTP dentro de HTTPS) bloqueado; Navegação Segura do WebView ativa.
- Acesso a arquivos locais pelo WebView desativado.
- Câmera, microfone e localização só chegam a um site HTTPS depois que o usuário permitir; abas privadas nunca guardam essa decisão.
- Permissões declaradas: `INTERNET`, `ACCESS_NETWORK_STATE`, `CAMERA`, `RECORD_AUDIO`, `MODIFY_AUDIO_SETTINGS`, `ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION` e `WRITE_EXTERNAL_STORAGE` **apenas no Android 8 e 9** (para salvar em Downloads nessas versões). Todas as permissões sensíveis são pedidas só na hora em que um site precisa.

### Limitação conhecida (WebView do Android)

Abas privadas compartilham os **cookies** com as abas normais — o WebView mantém um único repositório de cookies por app. Para apagar sessões após navegar em modo privado, use *Configurações → Limpar cookies*. O app informa isso em *Configurações → Sobre a navegação privada*.

## Plataforma para suas aplicações (Meus apps)

A pasta `app/src/main/java/com/collapse/browser/apps/` concentra essa arquitetura:

- `WebApp.kt` — modelo de um app (id, nome, URL, descrição).
- `WebAppRegistry.kt` — junta duas origens:
  1. **`app/src/main/assets/webapps.json`** — apps que vão embutidos no APK;
  2. apps cadastrados pelo próprio usuário em *Menu → Meus apps → + Adicionar app*.

Os apps aparecem na tela inicial e abrem como abas normais, então a navegação comum pela internet não é limitada. Exemplo de `webapps.json` para embutir o Quadro Infinito (troque pelo endereço real):

```json
{
  "version": 1,
  "apps": [
    { "id": "quadro-infinito", "name": "Quadro Infinito", "url": "https://SEU-ENDERECO/quadro", "description": "Quadro de anotações" }
  ]
}
```

O **Quadro Infinito** já vem embutido (`app/src/main/assets/apps/quadro-infinito/index.html`) e é servido pelo endereço seguro `https://appassets.androidplatform.net/assets/...` (`apps/LocalApps.kt`). Para embutir outra aplicação, coloque a pasta dela em `assets/apps/` e registre o endereço no `webapps.json`. Atalho: `collapse://quadro`.

### Quadro Infinito como Web App (WebAPK)

A mesma pasta tem `manifest.webmanifest`, `sw.js` (funciona offline) e `icons/`. O workflow `.github/workflows/quadro-pages.yml` publica o Quadro no GitHub Pages sempre que algo nessa pasta muda. Uma única vez, ative em *Settings → Pages → Source: GitHub Actions*. Depois, abra `https://oanonimomilionario.github.io/CollapseBrowser/` no Chrome do Android e toque em **Instalar** (no app ou no menu ⋮ → *Instalar app*): o Chrome gera um WebAPK, com ícone próprio e tela cheia.

Apps em desenvolvimento podem usar `http://localhost:PORTA` ou o IP da sua rede local (`http://192.168.0.10:3000`).

## Estrutura

```
CollapseBrowser/
├── .github/workflows/android-build.yml   ← compila o APK no GitHub
├── build.gradle.kts / settings.gradle.kts / gradle.properties
├── gradlew, gradlew.bat, gradle/wrapper/  ← Gradle Wrapper 8.14.3
└── app/
    ├── build.gradle.kts                   ← AGP 8.10.1, Kotlin 2.1.21, SDK 26–35
    └── src/main/
        ├── AndroidManifest.xml
        ├── assets/webapps.json
        ├── java/com/collapse/browser/
        │   ├── apps/      WebApp, WebAppRegistry
        │   ├── browser/   TabManager, BrowserTab, WebViewConfigurator,
        │   │              CollapseWebViewClient, CollapseChromeClient,
        │   │              UrlResolver, DownloadHelper, BrowserCallbacks
        │   ├── data/      SettingsStore, SiteListStore, DownloadsStore, SearchEngine
        │   ├── ui/        MainActivity, LinkListActivity, DownloadsActivity,
        │   │              AppsActivity, SettingsActivity, AboutActivity, adaptadores e diálogos
        │   └── util/      extensões de View
        └── res/           layouts, ícones vetoriais, tema, cores, textos
```

## Como gerar o APK pelo celular (sem computador)

### Opção A — enviar o ZIP (mais simples no celular)

O GitHub pelo navegador do celular não envia pastas, só arquivos soltos. Por isso o workflow sabe extrair o ZIP sozinho:

1. Crie um repositório novo no GitHub (pode ser privado), marcando **Add a README** para ele já ter a branch `main`.
2. No repositório: **Add file → Create new file**. No nome, digite exatamente `.github/workflows/android-build.yml` (as barras criam as pastas). Cole o conteúdo do arquivo `.github/workflows/android-build.yml` deste projeto e faça o commit.
3. **Add file → Upload files** e envie o arquivo **`CollapseBrowser.zip`** (sem renomear). Faça o commit.
4. Abra a aba **Actions**. O workflow extrai o ZIP, grava os arquivos no repositório e compila o APK (leva uns 5–10 minutos na primeira vez).
5. Ao terminar (✓ verde), abra a execução e baixe **CollapseBrowser-debug-apk** em *Artifacts*. É um .zip com o APK dentro.
6. No Android, abra o APK e permita "instalar apps desconhecidos" para o navegador/gerenciador de arquivos quando for pedido.

Depois disso, qualquer alteração enviada para a `main` gera um APK novo. Para atualizar o projeto inteiro pelo celular, basta enviar um novo ZIP: ele substitui todos os arquivos (menos a pasta `.github`). Você também pode rodar manualmente em *Actions → Android Build → Run workflow*.

### Opção B — git no celular

Com um cliente git para Android (por exemplo Termux com `pkg install git`), extraia o ZIP e rode:

```bash
cd CollapseBrowser
git init -b main
git add .
git commit -m "Collapse Browser"
git remote add origin https://github.com/SEU_USUARIO/SEU_REPO.git
git push -u origin main
```

(O GitHub pede um *Personal Access Token* no lugar da senha.)

## Compilar no Android Studio

Abra a pasta `CollapseBrowser` em *File → Open*, aguarde a sincronização do Gradle e use *Run* ou *Build → Build APK(s)*. Requer JDK 17 (o Android Studio já inclui).

Pela linha de comando: `./gradlew assembleDebug` → `app/build/outputs/apk/debug/app-debug.apk`.

## APK Release assinado (futuro)

Nenhuma chave de assinatura está incluída. Quando quiser publicar:

1. Gere sua keystore (em um computador ou Termux): `keytool -genkeypair -v -keystore release.jks -keyalg RSA -keysize 2048 -validity 10000 -alias collapse`
2. Converta para texto: `base64 -w 0 release.jks`
3. No GitHub: *Settings → Secrets and variables → Actions → New repository secret* e crie:
   - `ANDROID_KEYSTORE_BASE64` — o texto do passo 2
   - `ANDROID_KEYSTORE_PASSWORD`
   - `ANDROID_KEY_ALIAS` — `collapse` no exemplo
   - `ANDROID_KEY_PASSWORD`

Com os segredos cadastrados, o workflow passa a gerar também **CollapseBrowser-release-apk**. Localmente, crie `keystore.properties` na raiz (já está no `.gitignore`) com `storeFile`, `storePassword`, `keyAlias` e `keyPassword`.

Guarde a keystore e as senhas em lugar seguro: sem elas não é possível atualizar o app assinado.

## Detalhes técnicos

- `minSdk 26` (Android 8.0), `targetSdk/compileSdk 35` (Android 15), interface edge-to-edge com barras do sistema pretas.
- Interface em Views + ViewBinding e Material Components 3 com tema próprio (`Theme.Collapse`).
- O APK de depuração usa o pacote `com.collapse.browser.debug`, então pode ficar instalado lado a lado com a versão Release (`com.collapse.browser`).
- Dados (histórico, favoritos, atalhos, apps, sessão de abas) ficam em `SharedPreferences` em formato JSON, sem bibliotecas extras.
