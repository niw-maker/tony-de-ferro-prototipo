"""Revisão completa de uma filmagem do voo (feita pelo FlightReel), para não deixar nada passar.

Uso: python ferramentas/revisar_voo.py <manobra> <angulo> [pasta_de_saida]

Lê os quadros run/screenshots/reel_<manobra>_<angulo>_NNN.png e faz:
1. Caixa do jogador: a câmera acompanha o jogador, então ele fica sempre no meio; a caixa é fixa em volta dele.
2. Folhas com TODOS os quadros em sequência (nenhum pulado), 8 x 5 por folha, numerados, recortados na caixa.
3. Saltos: quanto cada quadro muda em relação ao anterior dentro da caixa. Mudança brusca demais (o corpo virando de
   uma vez, o raio pulando de lugar, algo sumindo) vira alerta, com uma folha só dos suspeitos e dos vizinhos, ampliada.
4. Resumo em alertas.txt.
"""
import os
import sys

import numpy as np
from PIL import Image, ImageDraw

RAIZ = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SHOTS = os.path.join(RAIZ, 'run', 'screenshots')
manobra, angulo = sys.argv[1], sys.argv[2]
saida = sys.argv[3] if len(sys.argv) > 3 else os.path.join(RAIZ, 'run', 'revisao-voo', f'{manobra}_{angulo}')
os.makedirs(saida, exist_ok=True)
pre = f'reel_{manobra}_{angulo}_'
nomes = sorted(f for f in os.listdir(SHOTS) if f.startswith(pre) and f[len(pre):-4].isdigit())
if not nomes:
    sys.exit(f'nenhum quadro de {manobra} {angulo}')

LW, LH = 800, 450
pequenos = np.stack([np.asarray(Image.open(os.path.join(SHOTS, n)).convert('RGB').resize((LW, LH)), dtype=np.int16) for n in nomes])
# A câmera da filmagem acompanha o jogador, que fica sempre no meio da tela: a caixa é fixa, em volta dele (com
# espaço para os raios dos pés e das mãos).
x0, y0, x1, y1 = int(LW * .3), int(LH * .12), int(LW * .7), int(LH * .92)
recorte = pequenos[:, y0:y1, x0:x1]
saltos = [0.0] + [float(np.abs(recorte[i] - recorte[i - 1]).mean()) for i in range(1, len(recorte))]
corpo = np.array(saltos[2:]) if len(saltos) > 2 else np.array([0.0])
med = float(np.median(corpo))
mad = float(np.median(np.abs(corpo - med)))
limite = med + 6 * max(mad, .6)
suspeitos = [i for i, j in enumerate(saltos) if i > 1 and j > limite]

# Os quadros grandes, recortados na mesma caixa (na resolução original).
W0, H0 = Image.open(os.path.join(SHOTS, nomes[0])).size
ex, ey = W0 / LW, H0 / LH
caixa = (int(x0 * ex), int(y0 * ey), int(x1 * ex), int(y1 * ey))
TW = 225
TH = max(100, int(TW * (caixa[3] - caixa[1]) / max(1, caixa[2] - caixa[0])))


def quadro(i, w=TW, h=TH, marcar=False):
    im = Image.open(os.path.join(SHOTS, nomes[i])).convert('RGB').crop(caixa).resize((w, h), Image.LANCZOS)
    d = ImageDraw.Draw(im)
    d.rectangle((0, 0, 34, 13), fill=(0, 0, 0))
    d.text((2, 1), str(i), fill=(255, 80, 80) if marcar else (255, 255, 0))
    return im


COLS, LINHAS = 8, 5
por_folha = COLS * LINHAS
folhas = 0
for comeco in range(0, len(nomes), por_folha):
    parte = list(range(comeco, min(len(nomes), comeco + por_folha)))
    folha = Image.new('RGB', (COLS * TW, ((len(parte) + COLS - 1) // COLS) * TH), 'black')
    for k, i in enumerate(parte):
        folha.paste(quadro(i, marcar=i in suspeitos), ((k % COLS) * TW, (k // COLS) * TH))
    folhas += 1
    folha.save(os.path.join(saida, f'folha_{folhas:02d}.png'))

if suspeitos:
    vizinhos = sorted({j for i in suspeitos for j in (i - 1, i, i + 1) if 0 <= j < len(nomes)})[:24]
    BW, BH = 450, int(450 * TH / TW)
    folha = Image.new('RGB', (4 * BW, ((len(vizinhos) + 3) // 4) * BH), 'black')
    for k, i in enumerate(vizinhos):
        folha.paste(quadro(i, BW, BH, i in suspeitos), ((k % 4) * BW, (k // 4) * BH))
    folha.save(os.path.join(saida, 'suspeitos.png'))

with open(os.path.join(saida, 'alertas.txt'), 'w', encoding='utf-8') as f:
    f.write(f'{manobra} {angulo}: {len(nomes)} quadros, {folhas} folhas, caixa {caixa}\n')
    f.write(f'salto mediano {med:.2f}, limite {limite:.2f}\n')
    for i in suspeitos:
        f.write(f'SALTO no quadro {i}: {saltos[i]:.2f}\n')
print(f'{manobra} {angulo}: {len(nomes)} quadros, {folhas} folhas, {len(suspeitos)} saltos suspeitos {suspeitos[:20]}')
