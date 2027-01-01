# MZN Liquid Launcher

Launcher Android nativo (Kotlin + Jetpack Compose) que deixa o celular com
visual inspirado no iOS / Liquid Glass: ícones e menus de vidro translúcido
sobre o seu papel de parede, dock flutuante, relógio grande e
personalização de praticamente tudo. A partir da 1.5.0 ele tem **temas**:
além do Liquid Glass, o tema **Harry Potter** (pergaminho dourado, velas
flutuantes, castelo em silhueta, ícones circulares marrom/laranja/creme,
selo 9¾ e relógio em fonte serifada), trocável em Personalizar → Temas do
launcher sem perder layout, pastas ou widgets.

> Projeto independente, sem vínculo com Apple ou Google. "Liquid Glass" aqui
> descreve apenas o estilo visual de vidro translúcido.

## Recursos

- **Tela inicial estilo iOS**: grade de ícones com cantos arredondados,
  relógio/data grandes e **dock flutuante translúcido**.
- **Vidro de verdade sobre o wallpaper**: a janela do launcher é
  transparente e mostra o papel de parede do sistema atrás dos painéis.
- **Gaveta de apps completa** com busca e ícones reais dos apps instalados.
- **Temas do launcher** (1.5.0): Liquid Glass e Harry Potter, com prévia
  visual em Personalizar. O tema troca fundo próprio, painéis, tiles dos
  ícones, relógio e cores dos botões; o papel de parede pode ser trocado
  depois (imagem, GIF, vídeo ou sistema) sem desfazer o tema, e a opção
  "Do tema" volta ao fundo dele.
- **Central de controle própria** (1.6.0): deslize para baixo a partir do
  relógio ou toque na pílula "Central de controle" na home. Ela segue o
  tema ativo (Liquid Glass ou Harry Potter, com card de conexões 2x2, card
  de música, sliders verticais de brilho/volume e botões circulares).
  Lanterna, volume e mídia alternam direto; brilho/rotação usam a
  permissão "modificar configurações" e o Não Perturbe o acesso próprio
  dele, concedidos pelo usuário; Wi-Fi, Bluetooth, modo avião e dados
  móveis abrem o painel oficial do Android, porque o sistema não deixa o
  launcher alternar esses itens nem trocar o visual da cortina dele.
- **Personalização persistente** (salva no aparelho):
  - transparência/opacidade do vidro;
  - cor/tint do vidro (9 presets: Cristal, Grafite, Azul, Céu, Roxo,
    Rosa, Verde, Dourado e Vermelho);
  - brilho e borda do vidro;
  - raio dos cantos arredondados;
  - tamanho dos ícones;
  - número de colunas da grade;
  - mostrar/ocultar nomes dos apps;
  - tema claro, escuro ou automático;
  - favoritos da tela inicial e apps do dock (até 5), escolhíveis.
- **Orientação horizontal de verdade**: em paisagem o layout se reorganiza
  (relógio à esquerda, grade maior e dock lateral), sem travar em retrato.
- **Menu de vidro ao pressionar e segurar** um ícone: abrir, favoritar,
  fixar no dock, informações do app e desinstalar.
- **Wallpapers personalizados**:
  - imagem da galeria como fundo do launcher (com permissão duradoura,
    continua após reiniciar), com opção de aplicar também como papel de
    parede do sistema, mediante confirmação;
  - **GIF animado** da galeria em loop como fundo;
  - **vídeo (MP4/WebM)** da galeria em loop, mudo, como fundo — pausa
    sozinho quando você abre outro app;
  - **wallpaper animado embutido**: gradiente com bolhas de vidro em
    movimento, 6 paletas de cores (Oceano, Aurora, Pôr do sol, Uva, Menta
    e Grafite dourado), sem precisar de arquivo;
  - escurecimento e desfoque (blur) do fundo, velocidade da animação e
    botão de pausar animações para economizar bateria;
  - **live wallpaper do sistema**: o gradiente animado também funciona
    como papel de parede animado do Android inteiro (tela de bloqueio e
    outros launchers), ativável em Personalizar → Papel de parede.
- **Ícones animados** configuráveis: flutuar suave, balanço, brilho
  varrendo (shine) ou pulso, com intensidade e velocidade ajustáveis,
  animação ao tocar (bounce) e escolha de animar só home/dock ou também
  a gaveta. Dá para desligar tudo.
- **Ícones vivos** na home: relógio com segundos e calendário com o dia
  atual, atualizados em tempo real (desligáveis).
- **Profundidade da foto estilo iOS**: ao escolher uma foto como wallpaper,
  o assunto principal (pessoa, pet ou objeto) é recortado no próprio
  aparelho com ML Kit Subject Segmentation — sem enviar a foto para
  servidor — e desenhado na frente do relógio, com parallax ao inclinar o
  celular. Intensidade, tamanho e posição do recorte são configuráveis;
  se nenhum assunto claro for encontrado, a foto continua normal.
- **Ferramentas nativas** (botão Ferramentas na home):
  - **Limpador de cache**: limpa o cache do próprio launcher mostrando o
    espaço liberado, limpeza automática diária opcional e lista dos apps
    com maior cache (com acesso ao uso concedido), abrindo a tela de cada
    app para limpar com um toque;
  - **Hibernar apps (estilo Greenify)**: marque apps para encerrar
    processos em segundo plano, manualmente ou ao bloquear a tela, com
    lista de protegidos (telefone e mensagens nunca são fechados) e
    atalho para forçar a parada na tela do app;
  - **Nível de bolha**: bolha 2D com ângulos X/Y em graus, calibração,
    trava de leitura, vibração e som opcional ao nivelar;
  - **Monitor de temperatura e desempenho**: temperatura e nível da
    bateria, RAM, armazenamento livre e carga do sistema em tempo real,
    mais um **widget** para a tela inicial do Android.
- Interface em **português (pt-BR)**.

## Screenshots

<!-- Adicione capturas de tela aqui depois de instalar no aparelho. -->
_Screenshots em breve — instale o APK e capture a tela inicial em retrato e
em paisagem para ilustrar esta seção._

## Como instalar (APK pronto)

1. Baixe o APK na aba **Releases** deste repositório (ou no artifact do
   workflow em **Actions**).
2. Instale o APK no Android (pode ser necessário permitir "instalar apps
   desconhecidos" para o navegador/gerenciador de arquivos).
3. Abra o **MZN Liquid Launcher** e toque em **Personalizar →
   Abrir configurações de tela inicial**, ou vá em
   **Configurações → Apps → Apps padrão → App inicial** e escolha
   **MZN Liquid Launcher**.
4. Aperte o botão Home: pronto, seu celular está com visual de vidro.

Para voltar ao launcher anterior, repita o passo 3 escolhendo o launcher
original do aparelho.

## Como compilar

Requisitos: JDK 17 e Android SDK (API 35). Com o Android Studio, basta
abrir a pasta do projeto e rodar o app.

Pela linha de comando, com Gradle 8.9 instalado:

```bash
gradle assembleDebug
# APK em app/build/outputs/apk/debug/app-debug.apk
```

O workflow do GitHub Actions (`.github/workflows/android.yml`) compila os
APKs debug e release (sem assinatura) a cada push na `main`, publica os
arquivos como artifact e cria uma release com o APK debug.

## Permissões

O launcher **não pede permissões perigosas** e não acessa a internet.
Ele lista os apps lançáveis instalados (declaração `<queries>` no
manifesto, exigida pelo Android 11+) para montar a grade e a gaveta.
Imagens, GIFs e vídeos de fundo são escolhidos por você no seletor do
sistema (Photo Picker / documentos), sem permissão ampla de galeria; o
app guarda só a permissão de leitura daquele arquivo. A permissão
`SET_WALLPAPER` (normal, sem diálogo) só é usada quando você confirma
"aplicar também como papel de parede do sistema". As Ferramentas usam
`KILL_BACKGROUND_PROCESSES` (hibernar marcados), `VIBRATE` (nível de
bolha) e `PACKAGE_USAGE_STATS` — esta última só funciona se você conceder
manualmente em Configurações → Acesso ao uso, e serve para listar cache e
apps recentes. O modelo de segmentação da profundidade é baixado pelo
Google Play services e roda no aparelho; a foto não sai do celular.

## Limitações honestas

- **Blur real do wallpaper**: o Android não oferece, de forma geral, um
  desfoque do papel de parede atrás de janelas de outros apps (isso varia
  por fabricante e versão). O efeito aqui é **vidro translúcido com tint,
  brilho e borda luminosa sobre o wallpaper real**, que fica visível pela
  janela transparente — bem próximo do visual, sem prometer o que o
  sistema não permite.
- **GIF/vídeo animado é fundo do launcher**: para o papel de parede
  animado valer no Android inteiro, o sistema exige um Live Wallpaper
  Service — o app inclui um com o gradiente embutido (cores e velocidade
  das suas configurações). GIF/vídeo da galeria como live wallpaper do
  sistema ainda não é suportado.
- **Blur do fundo** usa o desfoque do Compose (Android 12/API 31+); em
  versões anteriores, o escurecimento continua funcionando e o blur é
  ignorado. GIF animado exige Android 9 (API 28+); antes disso aparece o
  primeiro quadro, estático.
- **Limpar cache e forçar parada de outros apps**: sem root, o Android
  não permite que um app faça isso por outro. O limpador limpa o cache do
  próprio launcher e leva você à tela certa de cada app; o hibernador usa
  `killBackgroundProcesses`, cujo efeito o Android moderno limita (apps
  podem voltar), e oferece o atalho para forçar a parada manualmente.
  Nada aqui usa root nem acessibilidade para clicar sozinho.
- **Temperatura da CPU e uso total de CPU** não são expostos de forma
  confiável sem root; o monitor mostra temperatura da bateria, carga do
  sistema e consumo do próprio launcher.
- **Profundidade da foto** depende da segmentação: fotos com assunto
  claro e bem focado funcionam melhor; bordas podem ficar imperfeitas e
  o recorte aparece sobre a área do relógio, não sobre a tela inteira.
- **Notificações nos ícones (badges)** ainda não são suportadas.
- **Pastas e páginas múltiplas** da tela inicial ainda não existem;
  favoritos + gaveta com busca cobrem o uso diário.
- O APK das releases é **debug, sem assinatura de loja** — ideal para uso
  pessoal e testes, não para publicação na Play Store.

## Tecnologia

- Kotlin + Jetpack Compose (Material 3)
- `minSdk 26`, `targetSdk 35`
- Preferências salvas localmente com SharedPreferences
- Licença MIT
