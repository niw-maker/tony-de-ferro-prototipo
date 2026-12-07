# Visão do protótipo (Fase 1)

Decisões conversadas com o Lucas em 05/12/2026. As ideias originais estão nas notas do Google Keep "Passos e estruturação do mod homem de ferro", "Conceito do Mod: Imersão Tony Stark" e "Progressão e Funcionalidades das Armaduras".

## Objetivo

O jogador tem que se sentir um gênio da engenharia como o Tony Stark: tudo é construído à mão, peça por peça, no estilo *My Summer Car* / *Car Mechanic Simulator*.

A Fase 1 é um **protótipo inteiro de teste**: construir e testar os **repulsores de mão e de pé, sem armadura**. Ela serve para descobrir o que funciona antes de começar o mod de verdade. O ritmo é **bem devagar**: cada etapa é testada à mão pelo Lucas até ficar perfeita, e só então a próxima começa. O visual tem que ser de altíssimo nível ("nem parece Minecraft").

**Fora do protótipo:** caverna e Mark I, minérios e máquinas de fabricação, reator arc, JARVIS, scanner, armadura completa e progressão de projetos.

## Decisões

- **Base:** Minecraft 1.20.1, Forge 47.4.28 e Java 17. Pode usar as bibliotecas necessárias (GeckoLib para modelos animados, playerAnimator para a pose de voo).
- **Modelos:** provisórios, feitos de cubos simples. Os bonitos vêm depois.
- **Mesa:** multibloco de 4x3 blocos onde a armadura inteira fica deitada, com os membros separados (desenho do Lucas em `desenho-mesa-lucas.png`). No protótipo só as manoplas e as botas são montadas; cabeça e tronco ficam reservados. Cada ação exige o equipamento montado junto: estação de solda com estanho (temperatura, fluxo, esponja, sugador), soprador térmico, fonte de bancada com multímetro e ferramentas de mão (chaves, alicates, desencapador, pinça, lupa).
- **Interação mista:** as peças grandes são colocadas clicando no mundo. Clicar numa parte abre a visão de perto dela para o trabalho fino. Na tela aparecem só as ferramentas flutuando, sem mãos.
- **Projeto em holograma:** ao pegar uma peça, um holograma mostra **onde** ela vai, mas **não a ordem**. A ordem se descobre pela física (uma peça tapa a outra) e pelas consequências, com pistas (falha, faísca, multímetro). Todos os projetos já vêm liberados, e o jogador não precisa saber eletrônica de verdade.
- **Repulsor da mão = manopla** (mão + antebraço, repulsor na palma) e **repulsor do pé = bota** (pé + canela, propulsor na sola). São projetos diferentes, e cada peça entra por cima ou pela ponta do membro. O do pé é maior e sustenta o peso. O da mão é menor e preciso, serve para estabilizar e, no futuro, para atirar. As partes são: carcaça e fixação; bobina, estabilizador e emissor; refrigeração; placa de controle; chicote de fios e conectores (cortar, desencapar, soldar e isolar com termo-retrátil); bateria própria de cerca de 10 minutos de uso.
- **Solda:** encostar o ferro, segurar e alimentar o estanho. O resultado (boa, fria ou queimada) tem que ficar **muito visível**, para o jogador nunca ficar perdido.
- **Erros:** falha durante o uso, faísca, curto e dano. O multímetro mede ponto a ponto, e dá para desmontar e dessoldar.
- **Teste:** primeiro preso num suporte de testes na bancada, depois no corpo (mão, pés e voo pairando).
- **Potência ajustável:** mais força significa menos controle, mais calor e mais gasto de bateria. Cada jogador acha o equilíbrio que consegue controlar.
- **Voo:** controle simples (espaço, Shift e WASD), com animação e inércia perfeitas. Batidas danificam os componentes e o jogador, e ele cai.

## Etapas

Cada etapa só começa depois que o Lucas aprovar a anterior jogando.

1. Base do projeto e kit de testes (`/tonydeferro dev kit`).
2. Bancada multibloco.
3. Peças grandes e holograma.
4. Visão de perto.
5. Placa de controle.
6. Estação de solda.
7. Fios e chicote.
8. Fonte de bancada e multímetro.
9. Erros e consequências.
10. Teste preso na bancada.
11. Uso no corpo.
12. Voo.
13. Fechamento: o que deu certo e o que mudar no mod de verdade.
