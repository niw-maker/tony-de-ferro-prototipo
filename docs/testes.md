# Roteiro de testes

Cada etapa do protótipo tem um roteiro aqui. Uma etapa só termina quando o Lucas joga e aprova.

## Etapa 1: base do projeto e kit

1. Coloque o JAR de `build/libs` e o **GeckoLib 4.4.9** (Forge 1.20.1) na pasta `mods` do perfil Forge 47.4.28. Ou rode `.\gradlew.bat runClient`.
2. Abra um mundo com comandos liberados.
3. Rode `/tonydeferro dev kit`. Deve aparecer "Kit da oficina entregue a 1 jogador(es)." e o inventário recebe 26 tipos de item.
4. Confira os nomes em português passando o mouse sobre cada item.
5. Abra o inventário criativo e confira a aba **Tony de Ferro: Oficina**, com os mesmos 26 itens.
6. Com o inventário cheio, rode o comando de novo: o que não couber cai no chão.

## Etapa 2: mesa de engenharia e equipamentos

1. Rode `/tonydeferro dev kit`: além dos itens, chegam a **Mesa de engenharia**, a **Estação de solda**, o **Soprador térmico** e a **Fonte de bancada**.
2. Coloque a mesa num lugar livre: ela ocupa **4 blocos de comprimento por 3 de largura** (desde a etapa 3). Com algo no caminho, ela não é colocada.
3. Clique com a mão vazia na mesa: o chat mostra os três equipamentos com ✘ vermelho.
4. Coloque a estação de solda a até **2 blocos** da mesa (na mesma altura, um bloco acima ou abaixo). Aparece "Estação de solda ligado à mesa" com um som. Longe demais, aparece o aviso laranja "sem mesa por perto".
5. Coloque os outros dois equipamentos e clique na mesa de novo: os três aparecem com ✔ verde.
6. Quebre qualquer bloco da mesa no sobrevivência: a mesa inteira some e cai **um** item. No criativo, nada cai.

## Etapa 3: membros na mesa e holograma

A mesa segue o desenho do Lucas (`docs/desenho-mesa-lucas.png` e `docs/layout-mesa.png`): a armadura fica deitada, com a cabeça na ponta esquerda e os pés na direita. Há 4 áreas de montagem: **manopla esquerda** (fundo), **manopla direita** (perto de você) e as **duas botas** no meio, indo até a ponta direita. Cabeça e tronco ficam para depois.

1. Se a mesa antiga (de 2 blocos) ainda estiver no mundo, quebre-a e coloque uma nova.
2. Pegue a **Bobina do repulsor**: nenhum holograma aparece, porque nenhum membro foi começado.
3. Pegue a **Estrutura da manopla**: aparecem dois hologramas azuis, um em cada braço. Clique perto de um deles para encaixar ali.
4. Com a estrutura no lugar, pegue cada peça e veja onde ela vai. A peça vai para o membro **mais perto de onde você clicou**.
5. Descubra a ordem da manopla: bateria, placa, dissipador, ventoinha, presilhas e a **placa do antebraço** (que fecha a eletrônica); na palma, bobina, **anel estabilizador** e **lente**; e os **dedos**. Peça no caminho ou sem apoio é recusada com um aviso laranja.
6. Monte a bota: estrutura da canela, **casco do pé** (fica em pé, com os dedos para cima), eletrônica na canela, **placa da canela** e o **propulsor pela sola**: bobina, anel e lente entram pela ponta, não por cima.
7. **Shift + botão direito com a mão vazia** numa peça a retira, se nada estiver no caminho dela e nenhuma peça depender dela para se apoiar. A estrutura sai por último.
8. Quebre a mesa com peças montadas: as peças caem no chão.
9. Coloque a mesa virada para outras direções e confira se tudo acompanha.

Referência de como fica montado: `docs/mesa-etapa3.png`.

## Etapa 4: visão de perto

1. Com algum membro começado na mesa, clique nele com a **mão vazia** (sem Shift). A câmera sai dos seus olhos e voa suavemente até ficar pertinho do membro. A interface do jogo e o seu personagem somem.
2. No alto aparece o nome do membro (ex.: "Manopla esquerda"); embaixo, a dica dos controles.
3. **Arraste o mouse** (com o botão apertado) para girar em volta do membro. A inclinação para entre quase de lado e olhando de cima.
4. Use a **roda do mouse** para aproximar e afastar: a câmera desliza, sem pulos.
5. Passe o mouse sobre as peças: a peça embaixo do cursor ganha um **contorno branco** e o nome dela aparece.
6. Aperte **Esc**: a câmera volta voando para os seus olhos e só então o controle volta.
7. Clique na mesa vazia (fora dos membros) com a mão vazia: continua mostrando os equipamentos ligados.
8. Teste nos 4 membros e com a mesa virada para outras direções.
9. Para testes: `/tonydeferro dev perto <x y z da mesa> <membro>` abre a visão de perto sem clicar.

Referências: `docs/visao-de-perto.png` (como fica) e `docs/visao-de-perto-quadros.png` (todos os quadros do voo de ida e de volta).

## Etapa 5: placa de controle

1. Num membro, monte a estrutura e a **placa de controle** (sem a placa do antebraço ou da canela por cima). A placa mostra as **trilhas e ilhas douradas**.
2. Abra a visão de perto e **clique na placa**: a câmera chega bem perto dela (começa devagar, acelera e freia). O título vira "Manopla esquerda › Placa de controle". **Esc** volta para o membro inteiro.
3. Embaixo está a **bandeja** com chip, capacitor e conector e quantos você tem. Clique num deles: ele fica destacado em azul e **flutua no cursor**, e as ilhas livres que o aceitam ganham **holograma azul**.
4. Clique numa ilha: o componente encaixa e sai do inventário (no criativo, não gasta). Cada placa leva **1 chip, 4 capacitores e 2 conectores**.
5. **Botão direito** solta o componente da mão. Sem nada na mão, passe o mouse num componente colocado (contorno branco e "Botão direito: tirar") e use o **botão direito** para tirá-lo: ele volta para o inventário.
6. Monte a placa do antebraço por cima e tente encaixar: aparece o aviso laranja "Placa do antebraço está por cima da placa: tire antes", e as ilhas não podem ser miradas através dela.
7. Tente tirar a placa de controle do membro (Shift + botão direito) com componentes nela: aparece o aviso "Placa de controle tem componentes: tire-os antes".
8. **Conector da bateria:** com a bateria montada (o dissipador e a ventoinha podem estar em cima), escolha o **conector** na bandeja. Além das duas ilhas da placa, aparece um holograma na **ponta da bateria virada para a placa**, onde ficam os terminais vermelho (+) e preto (−). Clique para encaixar. A placa do antebraço (ou a da canela) por cima bloqueia, e a bateria não sai do membro com o conector nela.
9. Quebre a mesa: os componentes caem junto com as peças.

Referências: `docs/placa-escolhendo.png`, `docs/placa-de-perto.png`, `docs/placa-coberta.png` e `docs/placa-aproximacao-quadros.png`.

## Etapa 6: estação de solda

Antes: coloque a **estação de solda** a até 2 blocos da mesa e monte uma placa com alguns componentes (sem a placa do antebraço por cima). Também valem os componentes da bateria.

1. Abra a visão de perto e clique na placa. À esquerda aparece a **barra de ferramentas** (1 ferro + estanho, 2 ferro + sugador, 3 fluxo, 4 esponja), e no canto de cima à direita fica o **painel da estação**: o ferro vai esquentando até a temperatura escolhida (− e + ou roda do mouse em cima do painel, de 200 a 450 °C).
2. Aperte **3** e clique numa perninha: o fluxo fica como uma película âmbar ("Com fluxo" na dica do mouse).
3. Aperte **1**, **segure o botão esquerdo** na perninha e espere: embaixo do painel aparece a temperatura da perninha (azul até 220 °C, laranja depois). Passou da marca branca, **segure o espaço** para pôr estanho até a barra chegar na faixa verde, e solte. Deve sair um **cone prateado** e a mensagem verde "Solda boa".
4. **Solda fria:** noutra perninha, segure o esquerdo e já aperte o espaço logo de cara. Sai uma bolinha fosca e encaroçada e a mensagem "Solda fria". Passe fluxo e reaqueça (segure o esquerdo uns 2 segundos) para consertar.
5. **Queimada:** suba o ferro para 450 °C e fique segurando numa perninha por uns 6 segundos. A solda vai **escurecendo aos poucos**, sobe fumaça escura e a placa fica com uma mancha marrom. Resultado: "Solda queimada".
6. **Pouco e demais:** pouco estanho deixa só um anelzinho ("Pouco estanho"); estanho demais vira uma bolota; nas perninhas do chip e dos conectores, que ficam pertinho, o excesso **escorre para a vizinha** com um brilho vermelho ("Ponte de estanho").
7. **Sugador:** aperte **2**, segure o esquerdo na solda até derreter e aperte o **espaço**: a solda some ("Estanho sugado"). Com ela fria, aparece "A solda ainda não derreteu".
8. **Ponta suja:** com o tempo (mais rápido em temperatura alta) o painel mostra a ponta sujando e ela passa menos calor. A tecla **4** limpa na esponja.
9. Tente tirar um componente soldado (botão direito sem ferramenta): aparece "Componente soldado: dessolde as perninhas antes de tirar".
10. Tire a estação de perto da mesa: o painel avisa e o ferro esfria.
11. Saia e entre no mundo: as soldas continuam como estavam.

Referências: `docs/solda-placa.png`, `docs/solda-boa-quadros.png`, `docs/solda-queimando-quadros.png` e `docs/solda-sugador-quadros.png`.

## Etapa 7: fios e chicote

Antes: estação de solda **e soprador térmico** a até 2 blocos da mesa. Na manopla, monte a estrutura, a bateria, a placa e a bobina, com o conector da bateria e os dois conectores da placa (sem a placa do antebraço, o dissipador e a ventoinha por cima).

1. **Plugues:** na bandeja aparece o **plugue de fio**. Escolha e clique nos encaixes azuis: eles só aparecem na boca dos conectores que já estão no lugar. Sem o conector, o aviso é "O plugue entra num conector". Tirar um conector com plugue avisa para tirar o plugue antes.
2. **Terminais da bobina:** com a bobina montada, aparece uma régua escura de terminais saindo dela (na manopla, virada para a placa; na bota, em cima da bobina). Passe o mouse num copinho com uma ferramenta: a dica mostra "+" ou "−".
3. **Holograma:** aperte **5** (fio vermelho). Aparecem os caminhos dos fios que faltam: vermelho no +, azul no −.
4. **Estender o fio:** clique no copinho + do plugue da bateria e depois no + do plugue de entrada da placa. O fio vermelho faz um arco entre os dois, e a segunda ponta continua presa num **rolo** deitado no tampo. Botão direito cancela o primeiro clique. Faça o preto (**6**) no −.
5. **Cortar:** aperte **7** (alicate) e clique no fio que vai até o rolo: o rolo some.
6. **Desencapar:** aperte **8** e **segure o esquerdo** na ponta do fio: aparece o cobre e, embaixo do painel, a medida em mm. O ponto bom é a faixa verde (4 a 7 mm). Pouco cobre deixa a solda fria; cobre demais fica aparecendo. Para refazer, o alicate na ponta apara o fio, que fica um pouco mais curto.
7. **Tubo:** aperte **9** e clique na ponta: o tubo preto entra no fio, um pouco longe do copinho. Se a ponta já estiver soldada, o aviso diz para dessoldar.
8. **Soldar:** com o ferro (**1**), solde o copinho como na Etapa 6. Teste também soldar uma ponta **sem desencapar**: sai fumaça escura e a mensagem diz que a capa derreteu (solda fria).
9. **Passar o tubo:** com o **9**, clique de novo na ponta soldada: o tubo desce e cobre o copinho e a solda.
10. **Encolher:** aperte **0** (soprador) e **segure o esquerdo** no tubo: sai ar quente do bocal, o tubo encolhe e fica brilhante. A barra mostra a porcentagem. Passando do ponto, aparece a barra vermelha "Queimando", o tubo fica marrom com bolhas e solta fumaça.
11. **Fora de ordem:** encolha um tubo ainda estacionado (antes de soldar): ele fica preso longe da solda e não desliza mais.
12. **Tirar:** o alicate no meio de um fio sem solda nas pontas tira o fio e devolve o fio de cobre. Com solda, ele avisa. A bobina com fio nos terminais não sai.
13. **Bota:** repita na bota. O fio da placa até a bobina dá a volta pela lateral, por fora do casco do pé.
14. Saia e entre no mundo: os fios, os tubos e os cortes continuam iguais.

## Etapa 8: fonte de bancada e multímetro

Antes: estação de solda e **fonte de bancada** a até 2 blocos da mesa, e o **multímetro** no inventário (o `/tonydeferro dev kit` entrega). Monte uma manopla inteira, com a placa completa e bem soldada, os quatro fios do chicote soldados nos plugues e na bobina.

1. **Bobina em espera:** com o chicote completo, a bateria já alimenta a placa, e a placa entrega só 15% para a bobina. Embaixo do título aparece "Bobina: 14% · tremendo (sem estabilizador)" e a bobina brilha fraco, piscando.
2. **Multímetro (tecla M):** aparece o painel do multímetro à direita. Clique num copinho (ponta vermelha) e depois em outro (ponta preta): as pontas aparecem encostadas e o visor mostra a tensão. Nos copinhos do plugue da bateria: uns 12 V. Nos terminais da bobina: uns 1,7 V. Invertendo as pontas, o número fica negativo. Botão direito tira as pontas.
3. **Achar defeito:** dessolde um copinho do chicote (ferro + sugador) e meça antes e depois dele: antes tem 12 V, depois, nada. Uma solda fria faz o número pular e a bobina piscar.
4. **Resistência (botão Ω):** nos terminais da bobina, 3,0 Ω. Num fio, de uma ponta à outra, quase zero. Sem solda numa ponta: "OL" (aberto).
5. **Continuidade (botão ♪):** com as pontas nas duas pontas de um mesmo fio, o multímetro apita.
6. **Fonte de bancada (tecla F):** clique num copinho (garra vermelha, +) e em outro (garra preta, −); as garras aparecem mordendo os copinhos, com o cabo saindo para fora do membro. No painel da fonte: − e + da tensão (0 a 60 V, de 0,5 em 0,5 V) e do limite de corrente (0 a 20 A, de 0,1 A), também com a roda do mouse em cima deles; com **Shift**, os passos são 10 vezes maiores. O botão liga e desliga a saída. Embaixo aparece o que ela está entregando.
7. **Bobina sozinha na fonte:** noutra manopla, monte só a estrutura e a bobina, prenda as garras nos terminais e ligue em 12 V / 5 A: a bobina acende forte, tremendo. Com o **estabilizador**, o brilho firma. Com a **lente** também e acima de 60%, saem anéis de ar da lente ("empurrando o ar!").
8. **Limite de corrente:** baixe o limite para 2 A: a tensão cai para uns 6 V, o painel mostra "LIMITANDO" e o brilho diminui.
8b. **Exagero queima:** na bobina sozinha, suba para 18 V: o cobre fica laranja, depois vermelho, solta fumaça e em uns 2 segundos queima (fica preta, estala, sai a mensagem e o multímetro mostra OL). Acima de 100% os anéis ficam maiores enquanto ela aguenta. Peça queimada se tira e se troca (não volta para o inventário).
8c. **Fonte na saída da placa:** com a manopla ligada pela bateria, prenda as garras nos terminais da bobina e ligue em 12 V: a bobina acende forte, mas o chip, recebendo tensão pela saída, estoura em segundos. Tensão demais na entrada da placa (mais de 20 V) também estoura o chip, e mais de 25 V estoura os capacitores. Corrente acima de 10 A num fio derrete a capa e abre o fio.
9. **Placa sem bateria:** tire o plugue da bateria, prenda as garras nos copinhos do plugue de entrada da placa e ligue: a saída da placa dá 15% do que a fonte manda.
10. Saia e entre no mundo: as garras e os ajustes da fonte continuam iguais.

## Etapa 9: erros e consequências

Antes: uma manopla inteira ligada pela bateria (como na Etapa 8), estação de solda perto da mesa.

1. **Curto por cobre demais:** num fio do chicote, desencapar além de 7 mm deixa o cobre aparecendo; a dica da ponta avisa "encosta no copinho vizinho (curto!)". Soldada assim no plugue da bateria, o cobre encosta no outro copinho: aviso "Curto-circuito!", faíscas no copinho e, em instantes, a bateria estufa (fica escura e inchada) com fumaça, e o aviso "A bateria estufou!". O fio do curto também pode derreter. Não precisa nem soldar: a ponta desencapada só apoiada no copinho faz mau contato (encosta e solta), e o curto acontece cada vez que ela encosta, com faíscas, até a bateria estufar. Com a capa (sem desencapar), não encosta em nada.
2. **Bateria estufada:** não dá mais tensão (o multímetro mostra 0 V no plugue). Para trocar: dessolde e tire os fios do plugue, tire o plugue, o conector e a bateria (ela vai para o lixo), e monte uma nova.
3. **Solda fria em uso:** deixe uma solda fria num copinho do chicote: além da bobina piscando, saem faíscas pequenas e estalos do copinho quando o contato abre. É a pista de onde está o defeito (confirme com o multímetro).
4. **Fios trocados:** direto na bobina não acontece nada (bobina não tem polaridade). Mas ligue o fio vermelho no − e o preto no + da entrada da placa (ou a fonte com as garras invertidas na entrada): o chip queima em segundos.
5. **Desmontagem completa:** dá para tirar tudo de novo, na ordem inversa: dessoldar (ferro + sugador), tirar os fios (alicate no meio), os componentes, os plugues e conectores e as peças grandes. Peça queimada não volta para o inventário.

## Etapa 10: teste preso na bancada

Antes: o **painel de testes** (novo; vem no `/tonydeferro dev kit`) a até 2 blocos da mesa. Monte um membro inteiro, ligado pela bateria, com **estabilizador e lente**. Cuidado com o que está na frente: o raio fere de verdade.

0. **Cabo do painel:** a placa tem um terceiro conector, o **de controle** (na borda dela), que precisa ser encaixado e soldado como os outros. Aperte **C** (cabo do painel) e clique nele: o cabo liga, e o painel passa a comandar **só essa placa** ("Cabo: Bota esquerda"). Com solda ruim no conector, o painel mostra "sem sinal!". Botão direito com a tecla C solta o cabo. Sem cabo, o botão de disparo não faz nada.
1. **Painel na visão de perto:** à direita aparece o "Painel de testes": a bateria do membro (%), a potência (− e +, de 10 em 10%; com Shift, de 50 em 50%) e o botão **DISPARAR**. O multímetro (M) passou para o canto de cima à esquerda.
2. **Manopla:** aperte DISPARAR: a placa manda a potência escolhida para a bobina, e sai um raio azul para cima da lente, com anéis, zumbido e "Bobina: …% · disparando!". O botão vira "PARAR O DISPARO". A manopla atira para cima: o coice empurra contra o tampo, e ela nunca solta.
3. **Raio:** bichos e jogadores na frente do raio levam dano e são empurrados; itens no chão voam. O alcance cresce com a potência (uns 8 blocos a 100%).
4. **Bateria:** descarrega com o disparo (uns 10 minutos a 100%; em espera dura muito mais). Descarregada, a bobina apaga. Para recarregar: garras da fonte de bancada no plugue da bateria, com mais de 12 V.
5. **Bota e presilhas:** a bota atira de lado, ao longo da mesa. Com as duas **presilhas de fixação** montadas, ela aguenta até 115%; com uma, até 80%; sem nenhuma, não aguenta nada. Passando do limite: aviso "As presilhas estão cedendo!", estalos e faíscas nas presilhas, e em seguida a bota **solta e voa** para o lado contrário do raio, rodopiando, com fumaça, e estoura ao bater no chão, espalhando as peças (as queimadas se perdem).
6. **Sobrecarga:** acima de 100% o painel mostra "SOBRECARGA": mais alcance e dano, mas a bobina esquenta e queima em segundos (Etapa 8).

## Etapa 11: uso no corpo

Antes: um membro inteiro montado e funcionando (estabilizador e lente), **sem as presilhas**.

1. **Tirar da mesa:** Shift + botão direito na **estrutura** do membro: ele inteiro vira um item, o **Repulsor de mão** ou o **Repulsor de pé**, com tudo dentro (soldas, fios, peças queimadas, carga da bateria). Com presilhas montadas, aparece "Solte as presilhas antes". As garras da fonte e o cabo do painel saem sozinhos.
2. **Dica do item:** passando o mouse no item, aparecem de que lado ele saiu, a bateria (%) e se tem peça queimada.
3. **Aba do traje (tecla J):** abre a tela do traje, com o seu boneco no meio e um lugar para cada membro: mão direita, mão esquerda, pé direito e pé esquerdo. Cada lugar só aceita o repulsor do seu lado (o que saiu da área de mesmo lado na mesa). Arraste do inventário, ou Shift + clique. A bateria das mãos aparece embaixo do lugar.
4. **Vestido no corpo:** aparece no corpo o **próprio projeto que você montou**, com tudo à mostra (bateria, placa, componentes, fios, bobina, estabilizador, lente), preso por cintas de metal: a manopla nas costas do antebraço, com a mão dobrada para trás na ponta e a palma (a lente) virada para baixo; a bota na frente da canela, com o casco do pé na frente e a bobina e a lente debaixo da sola. Atalhos: botão direito com a bota na mão veste no pé; Shift + botão direito com a manopla veste na mão.
5. **Disparar as mãos do traje:** **segure R** (dá para trocar em Controles): as manoplas vestidas disparam o raio para onde você olha, com coice para trás. A bateria descarrega e aparece embaixo à esquerda da tela.
6. **Segurado:** o repulsor de mão também funciona segurado como item: segure o botão direito para disparar.
7. **Sem placa = sem controle:** um repulsor montado com a bateria ligada direto na bobina (sem placa) **dispara sozinho** enquanto estiver na mão ou no pé, até a bateria acabar. No pé, ele empurra você para cima.
8. **Pôr de volta:** botão direito na mesa com o repulsor na mão: ele volta inteiro para a área vazia do mesmo tipo mais perto do clique, como estava.

### Mudança na mesa (pedido do Lucas, desenho de 07/12/2026): presilhas, componentes e repulsor na ponta

A manopla e a bota são montadas na mesa **do jeito que vão no corpo**, como no desenho do Lucas:

- A **estrutura é uma fila de cinco presilhas de metal** (anéis quadrados) ligadas por uma lâmina em cima. O braço ou a canela encaixa por dentro delas.
- Os **componentes de funcionamento** (bateria, placa, dissipador, ventoinha, placa do antebraço ou da canela) ficam **em cima** das presilhas.
- Na **ponta**, encaixadas direto na última presilha: a **bobina**, o estabilizador e o **repulsor** (a lente), centrados no eixo. Não existe mais a mão de dedos nem o casco do pé nos projetos.
- **Vestido**, aparece exatamente o mesmo membro: as presilhas abraçam o braço ou a canela, os componentes ficam nas costas do antebraço ou na frente da canela, e a lente fica bem debaixo da mão ou da sola.

## Ajuste final: holograma do cabo do painel

Na visão de perto, escolha o **cabo do painel (tecla C)**: um **plugue fantasma azul** com contorno branco pulsando mostra a boca do conector de controle, na borda da placa, onde o cabo encaixa. Se o conector de controle ainda não foi montado, o holograma fica **laranja** e mostra o lugar dele na placa (monte antes de ligar o cabo). O holograma some quando o cabo já está ligado nesse membro.

## Etapa 12: voo com as botas

Antes: as duas botas montadas e funcionando (estabilizador e lente), tiradas da mesa e vestidas na aba do traje (J). Com uma bota só também dá, mas fica torto.

A **potência** segue a escala do filme (teclas **+** e **-**, o "=" e o "-" ao lado do Backspace): 1%, 2%, 3%, 5%, 7%, 10%, 15%, 20%, 30%, 50%, 75%, 100% e 150% (sobrecarga). Começa em 2%.

1. **Decolar:** pule e **segure espaço**: as botas ligam, o jato sai das solas e você sobe. Embaixo à esquerda aparece "Voando: potência X% · pulsos Y%".
2. **Pairar:** solte tudo: o estabilizador segura o peso e freia até parar no ar, em pé, com os braços abertos e as palmas para o chão. Com as manoplas vestidas, as **palmas também soltam jato para baixo**: são estabilizadores (como no filme), somam empuxo, diminuem o tremor e firmam as curvas; gastam a bateria e esquentam as manoplas enquanto voa.
3. **Andar devagar (1 a 3%):** W, A, S, D, espaço e Shift: a velocidade vai até o alvo aos poucos (arranca e freia suave); o corpo inclina um pouco para onde vai.
4. **Cruzeiro (10% ou mais, segurando W):** você vai para onde olha. Os braços ficam colados ao corpo com as palmas soltando jato para trás, e a cabeça levanta só o natural (uns 50°) para olhar à frente. O corpo deita ao longo do voo (de cabeça para baixo mergulhando, quase em pé subindo). **Nas curvas a velocidade gira mantendo o embalo**, como um avião, e o corpo **inclina para dentro da curva**; as pernas balançam um pouco para fora.
5. **Câmera:** inclina junto com o corpo nas curvas, o campo de visão abre com a velocidade e o som de vento cresce.
5b. **Pouso (Shift):** em qualquer potência a velocidade cai para uns 6 m/s (também vindo rápido para o chão com W + Shift): pousa sem bater.
6. **10%: sai disparado** (uns 90 m/s); **15%: cruzeiro rápido**; de 30% para cima chega no máximo (160 m/s). Mais potência, mais tremor.
7. **150% (texto vermelho):** sobrecarga: a bobina esquenta e pode queimar no ar.
8. **O jato sai sempre das solas**, ao longo das pernas, em qualquer pose (é curto: o raio longo é o das mãos).
9. **Disparar (R):** o corpo fica de frente para onde você mira, os braços apontam e o raio sai das palmas. Atirando, as mãos param de ajudar no voo. O coice empurra para trás; em 2% o estabilizador quase segura, em 1% você escorrega.
10. **Batida:** bater rápido machuca conforme a velocidade e pode quebrar uma peça; rápido demais, mata. No criativo não há dano: use `/gamemode survival`.
11. **No criativo:** com as botas vestidas, o voo do criativo fica desligado.

### Conferência por filmagem (para o Claude)

`gradlew runClient -Pservidor=127.0.0.1 -Preel` liga a filmagem automática (`FlightReel`): o arquivo `run/reel/go.txt` com "manobra ângulo" (manobras `decolar`, `cruzeiro`, `curvas`, `tiro`; ângulos `lado`, `tras`, `frente`, `baixo`, `persegue`) pilota o voo e salva um print por tick em `run/screenshots`. `python ferramentas/revisar_voo.py <manobra> <ângulo>` monta as folhas com todos os quadros e acusa saltos.
