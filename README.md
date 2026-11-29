# RAGE Engine — Android Scene Editor

Editor Android nativo de cenas 3D, feito com Kotlin, Jetpack Compose, Material 3 e OpenGL ES 3.0. O código-fonte Android e o workflow de CI ficam na raiz deste repositório.

## O que há nesta versão

- **Hub de projetos:** criação, retomada de projetos locais e cenas de exemplo.
- **Hierarquia:** menu de contexto por toque longo, criação de filho, duplicação recursiva, renomeação, copiar/colar entre cenas, desvinculação, exclusão com descendentes e salvamento/instanciação de prefab.
- **Inspector e componentes:** adição manual de colisor, corpo físico e script pelo botão ADD; controles para formato, dimensões, raio/altura, centro, camada/máscara, encaixe declarado à geometria, massa, gravidade, amortecimento, atrito, restituição, trigger, convexidade e colisão contínua.
- **Câmera de cena:** objetos Camera podem ser adicionados e marcados como primários. Play usa a câmera primária; se não houver câmera, a prévia fica preta. Não há personagem ou D-pad automático.
- **Física runtime em Play:** corpos dinâmicos são integrados por timestep fixo de 1/60 s, com gravidade, amortecimento linear, contatos e impulsos para pares caixa/caixa, esfera/esfera e esfera/caixa alinhados aos eixos. Inclui correção de penetração, atrito, restituição, triggers, filtros bilaterais de camada/máscara e limite de quatro substeps por frame. Os transforms simulados são temporários e não alteram nem salvam os transforms editados.
- **Renderização configurável:** perfis Low/Mid/High, qualidade, sombras, exposição, nuvens, custo de nuvens, taxa alvo de 30/45/60 FPS e limite de decodificação de texturas até 4K, limitado também pelo dispositivo.
- **Nuvens e contexto GLES:** o mapa volumétrico é invalidado quando `cloudDensity` muda; caches de nomes de recursos OpenGL são invalidados quando o contexto EGL é recriado.
- **Projetos e assets:** importação de modelos/texturas, organização em pastas virtuais, projetos multi-cena, autosave e exportação/importação dos formatos RAGE existentes.
- **Scripts:** templates para várias linguagens, associação a objetos, edição monoespaçada e contagem de linhas/caracteres. O código é salvo como asset de texto.
- **Preferência de idioma:** português (Brasil) e inglês (EUA) configuram o locale do Android; esta versão mantém parte dos rótulos do editor em português.
- **Configurações e build:** acesso às configurações do projeto/app e exportação de manifesto `.ragebuild.json`.

## Limites técnicos importantes

O runtime físico adicionado é uma primeira fatia CPU, não um backend geral. Somente objetos geométricos no nível raiz com collider habilitado de caixa ou esfera participam. Caixas são axis-aligned: rotação, cápsulas/malhas, transforms hierárquicos, broad phase acelerada, CCD, torques, dinâmica angular, juntas, veículos e corpos deformáveis não estão implementados. Colliders de cápsula/malha seguem editáveis e serializados, mas são ignorados pelo runtime. Não há benchmark em dispositivo nesta entrega.

O renderer continua em **OpenGL ES 3.0**. Esta versão não implementa Vulkan/RHI multi-backend, ray tracing/RTGI, SSR, probes, água simulada, runtime de scripting, partículas GPU ou APK executável dos jogos. Nuvens e atmosfera são efeitos procedurais no viewport, não um simulador meteorológico científico completo. O manifesto de build registra configurações; não compila o jogo. Scripts ainda não são compilados ou executados.

## Testes JVM e build do APK do editor

O projeto inclui testes JVM para o núcleo de física. Para rodá-los e compilar o editor localmente, instale JDK 17, Gradle 9.3.1 e Android SDK Platform 36 / Build Tools 36.0.0, configure `ANDROID_HOME` ou `ANDROID_SDK_ROOT`, e execute na raiz:

```bash
gradle --no-daemon testDebugUnitTest assembleDebug
```

O GitHub Actions executa os testes JVM em `main`/`master`, em pull requests e quando iniciado manualmente em **Actions → Build RAGE Engine APK**. Em seguida, configura JDK 17, Gradle 9.3.1 e Android SDK/API 36 e publica o artefato `RAGE-Engine-debug-apk` por 14 dias.

O APK de teste fica em `app/build/outputs/apk/debug/`. Esta saída é assinada com a chave debug padrão e não é adequada para distribuição na Play Store. Não há Gradle Wrapper incluído.
