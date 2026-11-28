# RAGE Engine — Android Scene Editor

Editor Android nativo de cenas 3D, feito com Kotlin, Jetpack Compose, Material 3 e OpenGL ES 3.0. O código-fonte Android e o workflow de CI ficam na raiz deste repositório.

## O que há nesta versão

- **Hub de projetos:** criação, retomada de projetos locais e cenas de exemplo.
- **Hierarquia:** menu de contexto por toque longo, criação de filho, duplicação recursiva, renomeação, copiar/colar entre cenas, desvinculação, exclusão com descendentes e salvamento/instanciação de prefab.
- **Inspector e componentes:** adição manual de colisor, corpo físico e script pelo botão ADD; controles para formato, dimensões, raio/altura, centro, camada/máscara, encaixe declarado à geometria, massa, gravidade, amortecimento, atrito, restituição, trigger, convexidade e colisão contínua.
- **Câmera de cena:** objetos Camera podem ser adicionados e marcados como primários. Play usa a câmera primária; se não houver câmera, a prévia fica preta. Não há personagem ou D-pad automático.
- **Renderização configurável:** perfis Low/Mid/High, qualidade, sombras, exposição, nuvens, custo de nuvens, taxa alvo de 30/45/60 FPS e limite de decodificação de texturas até 4K, limitado também pelo dispositivo.
- **Projetos e assets:** importação de modelos/texturas, organização em pastas virtuais, projetos multi-cena, autosave e exportação/importação dos formatos RAGE existentes.
- **Scripts:** templates para várias linguagens, associação a objetos, edição monoespaçada e contagem de linhas/caracteres. O código é salvo como asset de texto.
- **Preferência de idioma:** português (Brasil) e inglês (EUA) configuram o locale do Android; esta versão mantém parte dos rótulos do editor em português.
- **Configurações e build:** acesso às configurações do projeto/app e exportação de manifesto `.ragebuild.json`.

## Limites técnicos importantes

Os componentes de colisão e corpo físico são dados editáveis e serializados; esta base **não inclui um backend que detecte colisões ou simule física**, nem garante ajuste geométrico perfeito em tempo de execução. O encaixe à geometria é uma opção/configuração persistida, não um algoritmo de cooking de malha.

O renderer atual continua em **OpenGL ES 3.0**. A base não implementa Vulkan, ray tracing/RTGI, SSR, probes ou lightmaps, FSR/Arm ASR, nem APK executável dos jogos. O manifesto de build registra configurações; não compila o jogo. O workflow abaixo compila somente o APK debug do **editor**. Scripts ainda não são compilados ou executados.

## Build do APK do editor

O GitHub Actions roda automaticamente em `main`/`master`, em pull requests e também pode ser iniciado manualmente em **Actions → Build RAGE Engine APK**. Ele configura JDK 17, Gradle 9.3.1 e Android SDK/API 36 e publica o artefato `RAGE-Engine-debug-apk` por 14 dias.

Para compilar localmente, instale JDK 17, Gradle 9.3.1 e Android SDK Platform 36 / Build Tools 36.0.0, configure `ANDROID_HOME` ou `ANDROID_SDK_ROOT`, e execute na raiz:

```bash
gradle --no-daemon assembleDebug
```

O APK de teste fica em `app/build/outputs/apk/debug/`. Esta saída é assinada com a chave debug padrão e não é adequada para distribuição na Play Store. Não há Gradle Wrapper incluído.
