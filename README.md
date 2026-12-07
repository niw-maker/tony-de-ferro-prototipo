# Tony de Ferro

Mod para Minecraft Java **1.20.1**, **Forge 47.4.28** e **Java 17**, em que o jogador monta repulsores peça por peça, solda, mede com o multímetro e testa, como um gênio da engenharia.

Esta é a versão final da **Fase 1: protótipo dos repulsores de mão e de pé** (v0.13.0), feita etapa por etapa. A visão e as decisões estão em [docs/visao-do-prototipo.md](docs/visao-do-prototipo.md), e o roteiro de cada etapa em [docs/testes.md](docs/testes.md). O balanço final (o que deu certo e o que mudar no mod de verdade) está em [docs/fechamento-do-prototipo.md](docs/fechamento-do-prototipo.md).

## Como testar

1. Instale o **Minecraft 1.20.1 com Forge 47.4.28** (Java 17): [instalador do Forge 1.20.1-47.4.28](https://maven.minecraftforge.net/net/minecraftforge/forge/1.20.1-47.4.28/forge-1.20.1-47.4.28-installer.jar) ("Install client").
2. Baixe o `tonydeferro-0.13.0.jar` na página de **Releases** deste repositório e coloque na pasta `mods`, junto com as dependências:
   - **GeckoLib 4.4.9** para Forge 1.20.1: [Modrinth](https://modrinth.com/mod/geckolib/versions?g=1.20.1&l=forge);
   - **playerAnimator 1.0.2-rc1+1.20** para Forge (KosmX): [Modrinth](https://modrinth.com/mod/playeranimator/versions?g=1.20.1&l=forge).
3. Crie um mundo com comandos liberados e use `/tonydeferro dev kit` para ganhar a mesa, os equipamentos e todas as peças.
4. Ponha a **Mesa de engenharia** no chão e os equipamentos em volta. Monte uma manopla ou uma bota peça por peça: clique numa parte da mesa para abrir a **visão de perto**; as ferramentas ficam nas teclas 1 a 0, M, F e C.
5. Teste na bancada pelo **Painel de testes** (ligue o cabo com a tecla C no conector de controle da placa).
6. Para vestir: tire as garras da mesa, Shift + botão direito na estrutura do membro e coloque o item na aba do traje (tecla **J**).
7. Para voar: com as botas vestidas, pule e segure espaço. W vai para onde você olha, Shift pousa, + e - mudam a potência (1% a 150%) e R dispara as mãos.

O passo a passo de cada parte está em [docs/testes.md](docs/testes.md).

## Instalação

Coloque o JAR do mod, o **GeckoLib 4.4.9 para Forge 1.20.1** e o **playerAnimator 1.0.2-rc1+1.20 para Forge** (KosmX, para a pose do voo) na pasta `mods` do perfil Forge 47.4.28.

## Desenvolvimento

- `.\gradlew.bat build` gera o JAR em `build/libs`.
- `.\gradlew.bat runClient` abre o jogo de desenvolvimento. Com `-Pmundo="Nome do mundo"` (ou a variável de ambiente `ORG_GRADLE_PROJECT_mundo`), ele entra direto nesse mundo; com `-Pservidor=127.0.0.1`, entra direto no servidor de testes (`.\gradlew.bat runServer`), numa janela de 1600x900.
- `.\gradlew.bat test` roda os testes das regras de montagem.
- `python ferramentas/gerar_assets.py` gera os ícones, modelos de cubos, estados, drops e nomes provisórios. Os ids precisam ser os mesmos de `WorkshopItems.java` e `WorkshopBlocks.java`.

## Comandos de desenvolvimento

Só para operadores.

| Comando | Efeito |
|---|---|
| `/tonydeferro dev perto <x y z> <membro> [jogador]` | Abre a visão de perto de um membro da mesa (`hand_left`, `hand_right`, `foot_left`, `foot_right`), como se o jogador tivesse clicado nele. |
| `/tonydeferro dev kit [jogador]` | Entrega a mesa, os equipamentos, as peças, os consumíveis e as ferramentas de mão do protótipo. O que não couber no inventário cai no chão. |

## Mesa de engenharia

A mesa ocupa **4 blocos de comprimento por 3 de largura** e é colocada de uma vez à sua frente. A armadura fica deitada nela, como no desenho em `docs/desenho-mesa-lucas.png`. Quebrar qualquer bloco quebra a mesa inteira e derruba as peças montadas.

Os equipamentos (**estação de solda**, **soprador térmico** e **fonte de bancada**) se ligam à mesa quando ficam a até 2 blocos dela na horizontal e a até 1 bloco na altura. Ao colocar um equipamento, um aviso diz se ele ficou ligado. Clicar na mesa com a mão vazia mostra quais equipamentos estão ligados.

### Montagem dos membros

A mesa tem 4 áreas de montagem: as duas **manoplas** (mão e antebraço, com o repulsor na palma) e as duas **botas** (pé e canela, com o propulsor na sola). Coloque primeiro a **estrutura** do membro. Segurando uma peça perto da mesa, um **holograma azul** mostra onde ela vai, mas não a ordem. Clique com a peça para encaixá-la no membro mais perto do clique.

Cada peça entra por cima ou pela ponta do membro (o propulsor entra pela sola). Uma peça é recusada quando outra está no caminho ou quando falta apoio, e o aviso diz o motivo. **Shift + botão direito com a mão vazia** retira a peça mirada, se nada estiver no caminho e nenhuma peça depender dela; a estrutura sai por último.

### Visão de perto

Clique com a **mão vazia** num membro começado: a câmera voa até ele. **Arraste o mouse** para girar, use a **roda** para aproximar e passe o mouse sobre as peças para ver o nome de cada uma. **Esc** traz a câmera de volta. Clicar na mesa vazia mostra os equipamentos ligados.

### Placa de controle

Na visão de perto, **clique numa peça** para a câmera chegar perto dela. A placa de controle mostra trilhas e ilhas douradas onde encaixam **1 chip, 4 capacitores e 2 conectores**. Escolha o componente na **bandeja** embaixo da tela (ele flutua no cursor), e as ilhas livres que o aceitam ganham holograma; clique numa delas para encaixar. **Botão direito** solta o componente ou tira um já encaixado. A **bateria** também tem um encaixe de conector na ponta virada para a placa (é por ele que o chicote de fios vai ligar a bateria à placa). Com algo por cima da placa (como a placa do antebraço), não dá para mexer nela, e a placa não sai do membro com componentes.

### Solda

Com a **estação de solda** perto da mesa, a visão de perto ganha uma barra de ferramentas: **1** ferro + estanho, **2** ferro + sugador, **3** fluxo e **4** esponja. Segure o **botão esquerdo** numa perninha para esquentar e o **espaço** para pôr estanho (ou sugar, com o sugador). O resultado aparece na hora: cone prateado (boa), bolinha fosca (fria), escura com a placa manchada (queimada), anelzinho (pouco), bolota (demais) ou estanho escorrendo até a perninha vizinha (ponte). A temperatura do ferro se ajusta no painel, a ponta suja com o uso e limpa na esponja, e o fluxo deixa a solda mais fácil. A física da solda fica em `Soldering.java`.

### Fios

Os **plugues de fio** entram na boca dos conectores (da bateria e da placa), e a bobina já vem com uma régua de terminais. Cada copinho recebe um fio: **5** fio vermelho e **6** fio preto (clique no copinho de saída e depois no de chegada; o holograma mostra o caminho certo), **7** alicate (corta do rolo, apara a ponta ou tira o fio), **8** desencapador (segure: de 4 a 7 mm de cobre), **9** tubo termo-retrátil (enfie antes de soldar e passe por cima da solda depois) e **0** soprador (segure: encolhe; tempo demais queima). Os fios são desenhados como tubos redondos e desviam das peças montadas. A lógica fica em `Wiring.java` e o desenho em `WireRenderer.java`.

### Fonte de bancada e multímetro

A parte elétrica de cada membro é resolvida de verdade (análise nodal) a partir do que está montado, encaixado, soldado e ligado por fio: a bateria (12 V) alimenta a placa pelo chicote, e o chip entrega 15% para a bobina (espera). Solda fria é um mau contato que liga e desliga; queimada ou sem solda não conduz; ponte liga a perninha à vizinha. **M** escolhe o multímetro (tensão, resistência e continuidade, com as pontas vermelha e preta) e **F** as garras da fonte de bancada (tensão de 0 a 60 V e limite de 0 a 20 A). Exagerar estraga: a bobina acima de 100% esquenta e queima, o chip estoura com tensão demais (ou entrando pela saída da placa), os capacitores estouram acima de 25 V e o fio derrete acima de 10 A; a peça queimada precisa ser trocada (`Overload.java`). A bobina brilha conforme a tensão; firma com o estabilizador e, com a lente acima de 60%, empurra o ar. A lógica fica em `Circuit.java` e o desenho em `ElectricRenderer.java`.

### Erros e consequências

Os defeitos têm consequência e deixam pista: cobre desencapado demais encosta no copinho vizinho e dá **curto** (faíscas, o fio derrete e a bateria estufa); **solda fria** faz a bobina piscar e solta faíscas quando o contato abre; **fios trocados** (+ no −) queimam o chip. Peça queimada fica marcada, para de funcionar e precisa ser trocada; tudo pode ser desmontado de novo. As faíscas e a fumaça são desenhadas na escala das peças (`ElectricRenderer`, `SolderRenderer`).

### Teste preso na bancada

O **painel de testes** (equipamento perto da mesa) escolhe a potência (0 a 150%) e dispara o membro aberto na visão de perto: a placa manda essa fração para a bobina e, com estabilizador e lente, sai o raio, que fere e empurra o que está na frente. A bateria descarrega com o uso (uns 10 minutos a 100%) e recarrega pela fonte de bancada. O coice é segurado pelas presilhas de fixação; passou do que elas aguentam, o membro solta e voa pela oficina e estoura ao bater, espalhando as peças. A manopla atira para cima (o coice vai no tampo); a bota, de lado. A lógica fica em `Firing.java` e o membro solto em `LooseLimb.java`.

### Uso no corpo

Shift + botão direito na estrutura de um membro pronto (sem as garras da mesa) tira o membro inteiro da mesa como item, o **Repulsor de mão** ou o **Repulsor de pé**, com tudo dentro; botão direito na mesa com ele o põe de volta. Os membros são montados na mesa já no formato do corpo: uma fila de presilhas de metal onde o braço ou a canela encaixa, os componentes por cima e a bobina com o repulsor na ponta. Vestidos, aparecem exatamente como na mesa, com a lente debaixo da mão e da sola. A **aba do traje** (tecla J) tem um lugar para cada membro (mãos e pés, cada lado separado): vestidos, a manopla aparece no antebraço e a bota na perna, e as mãos disparam segurando R (raio para onde o jogador olha, coice para trás). O repulsor de mão também dispara segurado como item, com o botão direito. Código do traje em `Suit.java`, `SuitMenu.java` e `SuitScreen.java`. Sem placa, o repulsor dispara sozinho até a bateria acabar. A bateria aparece na tela. Código em `RepulsorItem.java`, `WornRepulsor.java` (servidor) e `RepulsorClient.java` (raio, bota na perna e bateria na tela).

### Voo

Com botas vestidas: pular e segurar espaço liga as botas; sem comando elas pairam e freiam; W voa para onde o jogador olha, A e D para o lado, espaço sobe e Shift desce. A potência (teclas + e -) segue a escala do filme: 1% é o voo de controle, 10% sai disparado, 15% é cruzeiro rápido, 100% é a força do tiro das mãos e 150% é sobrecarga (pode queimar a bobina). Mais potência, mais tremor, calor e bateria. Um pé mais forte que o outro escorrega e gira. Batidas rápidas machucam e quebram peças. A física fica em `Flight.java` (testada com JUnit): pairar persegue o comando com aceleração limitada; o cruzeiro gira o vetor velocidade para onde o jogador olha, mantendo o embalo. O voo no jogo do jogador fica em `FlightClient.java` (movimento liso, câmera e vento), a pose do corpo inteiro (girado na cintura, com molas amortecidas em `FlightSpring.java`) em `FlightPose.java`, e os membros (braços, mira, pernas) em `FlightAnimation.java`, com a biblioteca playerAnimator. O servidor gasta a bateria e esquenta as peças na potência escolhida (`Suit.java`). Para conferir o visual, `FlightReel.java` filma manobras automáticas (`-Preel`) e `ferramentas/revisar_voo.py` monta as folhas com todos os quadros.

Os projetos, as áreas e as regras ficam em `Assembly.java` e são testados com `.\gradlew.bat test`.

## Itens do protótipo

- **Peças dos membros:** estruturas da manopla e da bota, bobina, estabilizador, lente emissora, dissipador, microventoinha, placa de controle, chip controlador, capacitor, conector, célula de bateria, presilha, dedos articulados, placa do antebraço, casco do pé e placa da canela.
- **Consumíveis:** estanho, fluxo de solda, fio de cobre, tubo termo-retrátil e parafusos.
- **Ferramentas de mão:** chave de fenda, chave de boca, alicate de corte, desencapador, pinça, lupa, multímetro e sugador de solda.

Por enquanto são itens simples. A função de cada um chega nas próximas etapas.
