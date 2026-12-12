# Louvor Player para Android

App nativo (Kotlin + Jetpack Compose + Media3) do Louvor Player — Borges Tecnologias.
Usa a mesma API do site (`api.php`, token Bearer). Servidor padrão: `play.israelborges.com.br`
(a pessoa pode informar outro endereço na primeira abertura).

- Pacote: `br.com.borgestecnologias.louvorplayer`
- Android 8.0 (API 26) ou mais novo

## O que o app faz (versão 1.1.1)

- Escolha do servidor, login, **Novo usuário** (quando o cadastro público está aberto no servidor) e sair da conta.
- Início (todas as músicas, Tocar/Aleatório), Buscar (sem acento), Biblioteca (Favoritas, Playlists, Categorias) e **Opções**.
- Player com capa, letra, barra de progresso, anterior/próxima, aleatório, repetir e favoritar.
- Toca em segundo plano e com a tela desligada; controles na notificação, tela de bloqueio, fones/Bluetooth e central do carro
  (anterior/próxima, sem "±10 s").
- **Android Auto**: Favoritas, Playlists, Todas as músicas, Categorias e busca por voz.
- Igualar volume (LUFS do servidor) e pular silêncio do início/fim; contagem de reproduções após 30 s.
- Cache de até 1 GB das músicas tocadas e biblioteca salva no aparelho (abre mesmo sem internet).
- Menu ⋮ de cada música (ou toque longo): Tocar a seguir, Adicionar à fila, Favoritar, **Manter offline** e **Baixar MP3**
  (vai para Downloads/Louvor Player).
- Biblioteca → **Baixadas (offline)**; Opções → salvar favoritas/toda a biblioteca offline, remover offline, limpar cache.
- **Compartilhar trecho da letra** como imagem (mesmo cartão do site: 4 formatos, 16 temas + capa/cores da capa/cores
  próprias, 8 efeitos, 4 fontes, alinhamento, aspas, capa no rodapé e tamanho), pelo player (letra aberta) ou menu ⋮.
  Fonte com serifa lida de /system/fonts (Noto Serif), pois alguns fabricantes trocam a "serif" padrão.
- Botão **Tocar** vira **Tocando** (com ondas animadas) / **Continuar** quando a lista atual é a que está tocando.
- **Enviar músicas** do celular (Opções → Biblioteca), com título/artista vindos do nome "Artista - Título" e categoria.
- Opções: igualar volume, pular silêncio, **tempo de oração** (pausa com volume descendo), equalizador do Android,
  alterar senha, trocar servidor e sair.

### Novidades da 1.1.1 (offline completo)

- Ao baixar uma música para o offline, o app guarda também a **letra** e a **capa**: Modo Culto, letra no player,
  Compartilhar trecho, tela de bloqueio e notificação funcionam sem internet.
- O conteúdo de todas as **playlists** fica guardado: abrem e tocam sem internet (Biblioteca e "Suas playlists" no Início).
- **Baixar MP3** de uma música já baixada no app só copia o arquivo para Downloads/Louvor Player (na hora, sem internet).
- Músicas baixadas em versões anteriores recebem a letra e a capa sozinhas na próxima vez que o app abrir com internet.

### Novidades da 1.1.0 (tudo o que faltava do site)

- **Início igual ao site**: saudação e versículo do dia, atalhos (continuar, favoritas, aleatório, mais tocadas,
  adicionadas recentemente, tempo de oração, offline), Ouvidas recentemente, Suas playlists, Momento de oração,
  Joias para redescobrir e Categorias. "Todas as músicas" foi para a Biblioteca.
- **Aba Oração**: tempo de oração que conta só enquanto a música toca (+15/+30, pausar, encerrar), sincronizado com o
  site; meta diária, sequência de dias, gráfico da semana, mapa de 12 semanas, "Orou sem o app?" e **Orar juntos**
  (criar sala, entrar com código, convidar, ouvir sincronizado com o anfitrião).
- **Playlists**: criar, renomear, excluir, organizar a ordem, adicionar e remover músicas.
- **Editar música**: título, artista, álbum, categoria, letra, playlists e capa (imagem do celular, busca de capa,
  remover, usar no álbum inteiro). Administrador também pode excluir a música.
- **Modo Culto** (letra em tela cheia, rolagem automática pela música, tela acesa, tamanho da letra) e **Fila** no player.
- Busca também **dentro das letras** (pelo servidor).
- Opções: editar **perfil** (nome e foto), **tema de cor** (sincronizado com o site), **transição suave**, fade do fim
  do tempo de oração, **Diagnóstico de reprodução**, **Modo Carro**, **Importar do YouTube**, **Categorias** (admin).
- **Administração** (admin): Painel, Aprovações, Usuários (criar, editar, excluir, **ver como**), Capas e letras,
  Duplicadas, Backup (fazer, enviar, baixar, restaurar, excluir), Atualizar (enviar pacote e aplicar) e Ajustes.

## Como abrir e rodar

1. Instale o Android Studio: `sudo snap install android-studio --classic` e abra-o uma vez (ele baixa o SDK).
2. **File → Open** → pasta `louvor-player-android`. Aguarde o *Gradle Sync* (primeira vez baixa as bibliotecas).
3. No celular: Configurações → Sobre o telefone → toque 7× em "Número da versão" → Opções do desenvolvedor →
   ative **Depuração USB** (ou **Depuração por Wi-Fi**). Conecte e clique em ▶ **Run**.

### Testar o Android Auto
No celular, instale o app **Android Auto**, abra as configurações dele, toque 10× em "Versão" para liberar o
modo desenvolvedor e ative **Fontes desconhecidas**. No computador dá para usar o **Desktop Head Unit (DHU)** do SDK.

## Gerar para a Google Play

**Build → Generate Signed App Bundle / APK → Android App Bundle**, crie a chave (guarde o arquivo `.jks` e as senhas
em local seguro — sem ela não é possível publicar atualizações) e envie o `.aab` no Google Play Console.
A cada nova versão, aumente `versionCode` e `versionName` em `app/build.gradle.kts`.

## Compilar sem abrir o Android Studio

```
JAVA_HOME=~/.jdks/jbr-21.0.11 ~/.gradle/wrapper/dists/gradle-8.11.1-bin/*/gradle-8.11.1/bin/gradle --offline assembleDebug
~/Android/Sdk/platform-tools/adb install -r app/build/outputs/apk/debug/app-debug.apk
```
(O Java 25 que vem no Android Studio não roda o Gradle 8.11; use o JBR 21.)

## Estrutura

```
app/src/main/java/br/com/borgestecnologias/louvorplayer/
  LouvorApp.kt                 objetos únicos (Prefs, Api, Repository, cache de mídia)
  data/Api.kt                  cliente da API (login, register, bootstrap, tracks, lyrics, favoritos, contagem)
  data/Models.kt               Track, Playlist, Category, User, Bootstrap
  data/Repository.kt           biblioteca em memória + cache em disco, busca, listas
  data/Prefs.kt                servidor, token e opções
  playback/PlaybackService.kt  ExoPlayer + MediaLibrarySession (notificação, Bluetooth, Android Auto)
  playback/MediaItems.kt       Track → MediaItem, pastas do Android Auto, ganho de volume
  playback/PlayerConnection.kt MediaController para a interface
  ui/                          telas em Compose (login, biblioteca, player, Opções)
```
