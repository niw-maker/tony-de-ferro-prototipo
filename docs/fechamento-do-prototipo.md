# Fechamento do protótipo (Fase 1): o que deu certo e o que mudar

Escrito em 07/12/2026, ao fim das 13 etapas do protótipo dos repulsores (v0.1.0 a v0.12.0, de 05/12 a 07/12/2026). Cada etapa foi testada e aprovada pelo Lucas no jogo antes da próxima. Este documento guia o **mod de verdade** (Fase 2). A visão e as decisões originais estão em [visao-do-prototipo.md](visao-do-prototipo.md), e o roteiro de cada etapa em [testes.md](testes.md).

## Em números

- **12 versões publicadas** (uma por etapa; a Etapa 13 é este documento) no repositório privado `niw-maker/tony-de-ferro-mod`.
- **Cerca de 9.500 linhas de Java**, sem contar os testes, e **83 testes automáticos** (JUnit) da lógica pura: montagem, solda, fios, circuito, sobrecarga, disparo e voo.
- **Dois membros jogáveis**, a manopla e a bota, montados peça por peça, testados na bancada, vestidos e usados para atirar e voar.

## O que deu certo (manter no mod de verdade)

### A ideia central funciona

Montar à mão, peça por peça, e depois **usar o que montou** dá a sensação de Tony Stark que o projeto queria. O momento mais forte é ver no corpo **o próprio projeto que você fez**, com a bateria, a placa, os fios e as soldas à mostra, e sair voando com ele.

### Montagem e oficina

- **Holograma que mostra onde, mas não a ordem.** A ordem se descobre pela física (uma peça tapa a outra) e pelas consequências. Funcionou sem tutorial.
- **Visão de perto com ferramentas flutuando, sem mãos.** Ótima para o trabalho fino na placa, na solda e nos fios.
- **Solda com resultado muito visível** (boa, fria, queimada, ponte) e **fios de verdade** (cortar, desencapar, soldar, isolar com termo-retrátil). Dão profundidade sem exigir saber eletrônica.
- **Equipamentos de verdade em volta da mesa** (estação de solda, soprador, fonte de bancada, painel de testes), cada um com função própria.
- **Proteções de qualidade de vida** pedidas no caminho, que ficam no mod final:
  - a mesa pede duas pancadas para quebrar;
  - não dá para pôr bloco em cima da mesa;
  - as peças caem no chão quando a mesa quebra.

### Eletrônica que dá significado às consequências

- **Circuito calculado de verdade** (análise nodal em `Circuit.java`), com multímetro e fonte de bancada. Tudo o que acontece tem causa: mau contato, curto por cobre exposto, solda fria faiscando.
- **"Simulador de Tony Stark, não laboratório"** (decisão do Lucas na Etapa 8). O jogador **pode fazer besteira**: tensão e corrente demais queimam a bobina, o chip, os capacitores, os fios ou a bateria (`Overload.java`). Isso deixou o teste divertido em vez de punitivo.
- **Painel de testes ligado por cabo à placa** (pedido do Lucas: nada de HUD solto). Testar preso na bancada com as presilhas, e ver o membro se soltar e voar pela oficina sem elas, ficou memorável.

### Uso no corpo e voo

- **Aba do traje (J)** com um lugar para cada membro, e o membro vestido igual ao da mesa. Para isso a montagem teve que ser repensada, seguindo o desenho do Lucas: presilhas onde o braço encaixa, componentes por cima e repulsor na ponta.
- **Voo na escala do filme:** 1 a 2% é voo de controle, 10% sai disparado, 15% é cruzeiro rápido e 100% é a força do tiro das mãos.
- **Física de voo em dois modos.** Pairando, a velocidade persegue o comando. Em cruzeiro, ela **gira para onde se olha mantendo o embalo**, como um avião.
- **Pose do Homem de Ferro:**
  - o corpo inteiro gira na cintura, com molas;
  - pairando, fica em pé com as palmas para o chão;
  - em cruzeiro, fica deitado, com os braços colados e as palmas para trás;
  - nas curvas, inclina para dentro;
  - a cabeça levanta de forma natural;
  - as **mãos são estabilizadores** que ajudam a voar.
- **Shift como pouso** e **batidas que machucam e quebram peças:** o voo tem risco, mas é controlável.

### Jeito de trabalhar que funcionou

- **Lógica pura sem Minecraft** (montagem, solda, fios, circuito, sobrecarga, voo), testada com JUnit. Erros de física apareceram nos testes antes de chegar ao jogo, como o pairar subindo sozinho e a arrancada subindo 55 blocos.
- **Filmagem automática do voo** (`FlightReel` com `ferramentas/revisar_voo.py`): todas as manobras filmadas de vários ângulos e revisadas **quadro a quadro**. Vários defeitos só apareceram assim:
  - o raio fora das solas;
  - o corpo virando de costas ao atirar;
  - os jatos das palmas parecendo asas.
- **Mundos de teste prontos** a cada etapa, para o Lucas não ter que montar tudo de novo.
- **Uma versão por etapa aprovada**, com notas em português.

## O que mudar no mod de verdade

### Desenho e modelos

- **Projetar a peça vestida primeiro e derivar a montagem da mesa dela.** No protótipo a mão e a bota mudaram de forma várias vezes (mão de dedos, casco do pé, dobra no pulso) até a mesa e o corpo ficarem iguais. Começar pelo corpo evita esse retrabalho.
- **Trocar os cubos provisórios por modelos de verdade** (Blockbench com GeckoLib), mantendo as mesmas caixas de encaixe e os mesmos pontos de solda.
- **Passar os projetos para arquivos de dados.** O plano previa `data/tonydeferro/projetos/*.json`, mas as posições ficaram fixas no código (`Assembly.java`, `Wiring.java`). Com armadura completa (cabeça, tronco e mais membros), dados em arquivos são obrigatórios.

### Equilíbrio e regras

- **Calibrar o voo jogando:** velocidade por potência, quanto as mãos ajudam, dano das batidas, gasto de bateria. Os números atuais são um bom ponto de partida, mas foram ajustados em poucas sessões.
- **Dano do jato dos pés:** hoje o desenho acompanha as pernas, mas o dano vai reto para baixo.
- **Velocidade máxima × carregamento do mundo:** a 160 m/s o Minecraft não carrega o terreno à frente a tempo. Limitar a velocidade fora do modo "cruzeiro em altitude", ou aceitar isso.
- **O voo do criativo fica desligado com as botas.** Decidir se isso fica.

### Técnica

- **O voo roda no jogo do jogador** (para ficar liso), e o servidor confia no que ele manda (velocidade, batidas). Para multijogador de verdade, o servidor precisa conferir os limites: velocidade, empuxo possível com as peças vestidas e batidas.
- **Dependências obrigatórias:** GeckoLib e playerAnimator. Avaliar se a pose pode ser feita sem a playerAnimator, ou embutir a biblioteca no jar, para o jogador instalar menos coisas.
- **`CloseUp.java` tem 1.700 linhas.** Dividir a visão de perto por ferramenta antes de crescer.
- **Limpezas pendentes:** o kit ainda entrega a mão de dedos e o casco do pé, que não encaixam mais; mundos antigos guardam peças no formato velho.

### O que ficou de fora (era fora do protótipo de propósito)

Progressão e receitas (hoje tudo vem do kit), fabricação das peças (minérios e máquinas), caverna e Mark I, reator arc, JARVIS e scanner, armadura completa (cabeça e tronco na mesma mesa) e efeitos de voo como estrondo sônico, rastro e câmera que se afasta com a velocidade.

## Armadilhas técnicas que valem para o mod de verdade

- Brilhos e fumaça não gravam profundidade: desenhar **depois** das peças sólidas.
- Bloco antigo sem BlockEntity fica invisível depois de atualizar o mod: tratar a migração de mundos.
- RCON corta comandos longos: dividir as cenas de teste.
- Com a câmera em outra entidade, o jogo não desenha o próprio jogador. Para filmar, reposicionar a câmera em terceira pessoa.
- Na camada da playerAnimator, a posição "anterior" do jogador já foi atualizada: não medir velocidade ali.
- O servidor recusa movimento acima de 10 blocos por tick fora do um-jogador.

## Ordem sugerida para a Fase 2

1. **Formato final da manopla e da bota**, desenhado vestido, e modelos de verdade.
2. **Projetos em arquivos de dados** e mesa preparada para a armadura inteira.
3. **Progressão:** de onde vêm as peças (receitas e máquinas) e o caminho até o primeiro voo.
4. **Tronco e cabeça** (reator arc, HUD, JARVIS), usando o mesmo sistema de montagem.
5. **Servidor conferindo o voo** e efeitos finais (estrondo, rastro, câmera).
