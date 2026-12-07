"""Gera os assets provisórios da oficina: ícones e modelos dos itens, modelos 3D de cubos da bancada e dos
equipamentos, estados dos blocos, drops, tag de picareta e os nomes (pt_br e en_us).

Os ids precisam ser os mesmos de WorkshopItems.java e WorkshopBlocks.java. Rode da raiz do projeto:
    python ferramentas/gerar_assets.py
Tudo é de propósito simples: os modelos e texturas definitivos vêm depois do protótipo.
"""
import json
from pathlib import Path

from PIL import Image, ImageDraw

RAIZ = Path(__file__).resolve().parent.parent
ASSETS = RAIZ / "src/main/resources/assets/tonydeferro"

# Paleta comum dos ícones.
ACO = (150, 158, 168)
ACO_ESC = (88, 94, 104)
ACO_CLARO = (205, 212, 220)
OURO = (214, 170, 60)
VERMELHO = (170, 36, 36)
AZUL = (110, 210, 255)
AZUL_ESC = (30, 120, 190)
COBRE = (196, 110, 60)
COBRE_ESC = (130, 66, 34)
VERDE_PCB = (40, 120, 60)
PRETO = (30, 30, 34)
AMARELO = (240, 200, 40)
BRANCO = (236, 236, 236)


def carcaca_mao(d):
    d.rounded_rectangle((3, 3, 12, 12), 3, fill=VERMELHO, outline=PRETO)
    d.ellipse((5, 5, 10, 10), fill=ACO_ESC)
    d.ellipse((6, 6, 9, 9), fill=AZUL)


def carcaca_pe(d):
    d.polygon([(2, 4), (13, 4), (14, 12), (1, 12)], fill=OURO, outline=PRETO)
    d.ellipse((4, 6, 11, 11), fill=ACO_ESC)
    d.ellipse((6, 7, 9, 10), fill=AZUL)


def bobina(d):
    d.rectangle((3, 4, 12, 11), fill=ACO_ESC, outline=PRETO)
    for x in range(4, 12, 2):
        d.line((x, 4, x, 11), fill=COBRE)


def estabilizador(d):
    d.ellipse((2, 2, 13, 13), outline=PRETO, fill=ACO)
    d.ellipse((5, 5, 10, 10), fill=AZUL_ESC)
    d.line((7, 2, 7, 13), fill=ACO_ESC)
    d.line((2, 7, 13, 7), fill=ACO_ESC)


def lente(d):
    d.ellipse((2, 2, 13, 13), fill=ACO_ESC, outline=PRETO)
    d.ellipse((4, 4, 11, 11), fill=AZUL)
    d.point((6, 5), fill=BRANCO)


def dissipador(d):
    d.rectangle((2, 10, 13, 12), fill=ACO_ESC)
    for x in range(2, 14, 2):
        d.line((x, 3, x, 10), fill=ACO_CLARO)


def ventoinha(d):
    d.rectangle((2, 2, 13, 13), fill=PRETO)
    d.ellipse((3, 3, 12, 12), fill=ACO_ESC)
    d.polygon([(7, 7), (4, 4), (8, 4)], fill=ACO_CLARO)
    d.polygon([(8, 8), (11, 11), (7, 11)], fill=ACO_CLARO)
    d.ellipse((6, 6, 9, 9), fill=ACO)


def placa(d):
    d.rectangle((2, 3, 13, 12), fill=VERDE_PCB, outline=PRETO)
    d.line((4, 5, 11, 5), fill=OURO)
    d.line((4, 8, 8, 8), fill=OURO)
    d.line((8, 8, 8, 10), fill=OURO)
    for p in ((4, 10), (11, 10), (11, 7)):
        d.point(p, fill=ACO_CLARO)


def chip(d):
    d.rectangle((4, 4, 11, 11), fill=PRETO)
    for i in range(5, 11, 2):
        for p in ((i, 3), (i, 12), (3, i), (12, i)):
            d.point(p, fill=ACO_CLARO)
    d.point((5, 5), fill=ACO)


def capacitor(d):
    d.rectangle((5, 3, 10, 11), fill=AZUL_ESC, outline=PRETO)
    d.line((6, 4, 6, 10), fill=ACO_CLARO)
    d.line((6, 12, 6, 14), fill=ACO_CLARO)
    d.line((9, 12, 9, 14), fill=ACO_CLARO)


def conector(d):
    d.rectangle((3, 5, 12, 10), fill=BRANCO, outline=PRETO)
    for x in (5, 7, 9):
        d.rectangle((x, 7, x + 1, 8), fill=OURO)


def plugue(d):
    d.rectangle((3, 4, 12, 11), fill=PRETO, outline=ACO_ESC)
    d.rectangle((4, 2, 11, 4), fill=ACO_ESC)
    d.rectangle((5, 6, 6, 9), fill=OURO)
    d.rectangle((9, 6, 10, 9), fill=OURO)
    d.line((5, 11, 5, 14), fill=VERMELHO, width=2)
    d.line((10, 11, 10, 14), fill=PRETO, width=2)


def bateria(d):
    d.rectangle((3, 4, 12, 13), fill=PRETO, outline=ACO)
    d.rectangle((6, 2, 9, 3), fill=ACO)
    d.rectangle((5, 6, 10, 11), fill=AZUL_ESC)
    d.line((7, 7, 7, 10), fill=AMARELO)


def presilha(d):
    d.arc((2, 2, 13, 13), 200, 340, fill=ACO_CLARO, width=2)
    d.rectangle((2, 9, 4, 12), fill=ACO_ESC)
    d.rectangle((11, 9, 13, 12), fill=ACO_ESC)


def estanho(d):
    d.ellipse((2, 2, 13, 13), fill=ACO_CLARO, outline=ACO_ESC)
    d.ellipse((5, 5, 10, 10), fill=VERMELHO)
    d.line((12, 8, 15, 12), fill=ACO_CLARO)


def fluxo(d):
    d.rectangle((4, 4, 11, 13), fill=AMARELO, outline=PRETO)
    d.rectangle((5, 2, 10, 4), fill=PRETO)
    d.line((5, 8, 10, 8), fill=COBRE_ESC)


def fio(d):
    d.ellipse((2, 2, 13, 13), fill=COBRE, outline=COBRE_ESC)
    d.ellipse((5, 5, 10, 10), fill=COBRE_ESC)
    d.ellipse((6, 6, 9, 9), fill=PRETO)


def termo(d):
    for i, cor in enumerate((VERMELHO, PRETO, AZUL_ESC)):
        d.rectangle((2 + i * 4, 3, 4 + i * 4, 12), fill=cor)


def parafusos(d):
    for x, y in ((3, 3), (9, 6), (5, 9)):
        d.ellipse((x, y, x + 3, y + 3), fill=ACO_CLARO, outline=ACO_ESC)
        d.point((x + 1, y + 1), fill=ACO_ESC)


def chave_fenda(d):
    d.line((3, 12, 7, 8), fill=VERMELHO, width=3)
    d.line((8, 7, 13, 2), fill=ACO_CLARO, width=1)


def chave_boca(d):
    d.line((4, 11, 10, 5), fill=ACO, width=2)
    d.arc((9, 1, 15, 7), 90, 360, fill=ACO, width=2)


def alicate_corte(d):
    d.line((3, 13, 7, 8), fill=VERMELHO, width=2)
    d.line((8, 13, 8, 8), fill=VERMELHO, width=2)
    d.polygon([(6, 8), (9, 8), (12, 2), (9, 3)], fill=ACO)


def desencapador(d):
    d.line((3, 13, 7, 8), fill=AMARELO, width=2)
    d.line((8, 13, 8, 8), fill=AMARELO, width=2)
    d.rectangle((6, 3, 10, 8), fill=ACO)
    d.point((8, 5), fill=PRETO)


def pinca(d):
    d.line((4, 13, 10, 2), fill=ACO_CLARO)
    d.line((6, 13, 11, 3), fill=ACO_CLARO)
    d.line((4, 13, 6, 13), fill=ACO_ESC)


def lupa(d):
    d.ellipse((2, 2, 10, 10), outline=ACO_ESC, width=2, fill=(170, 220, 240))
    d.line((9, 9, 14, 14), fill=PRETO, width=2)


def multimetro(d):
    d.rounded_rectangle((3, 1, 12, 14), 2, fill=AMARELO, outline=PRETO)
    d.rectangle((5, 3, 10, 6), fill=(150, 190, 150))
    d.ellipse((6, 8, 9, 11), fill=PRETO)
    d.point((5, 13), fill=VERMELHO)
    d.point((10, 13), fill=PRETO)


def sugador(d):
    d.line((3, 13, 12, 4), fill=ACO_CLARO, width=3)
    d.line((12, 4, 14, 2), fill=PRETO)
    d.rectangle((2, 12, 4, 14), fill=AZUL_ESC)


def dedos(d):
    for i, x in enumerate((3, 6, 9, 12)):
        d.rectangle((x, 2 + (i % 2), x + 1, 10), fill=OURO, outline=COBRE_ESC)
    d.rectangle((2, 10, 14, 13), fill=ACO_ESC)


def placa_antebraco(d):
    d.rounded_rectangle((2, 2, 13, 13), 3, fill=VERMELHO, outline=PRETO)
    d.rectangle((5, 4, 10, 11), fill=(200, 60, 60))


def casco_pe(d):
    d.polygon([(3, 2), (10, 2), (10, 9), (14, 11), (14, 14), (3, 14)], fill=VERMELHO, outline=PRETO)
    d.line((4, 12, 13, 12), fill=OURO)


def placa_canela(d):
    d.rounded_rectangle((4, 1, 11, 14), 2, fill=VERMELHO, outline=PRETO)
    d.rectangle((6, 3, 9, 12), fill=OURO)


# Ferramentas seguradas como ferramenta (modelo "handheld").
SEGURADAS = {chave_fenda, chave_boca, alicate_corte, desencapador, pinca, lupa, sugador}

# id, nome em português, nome em inglês, desenho (mesma ordem de WorkshopItems.java)
ITENS = [
    ("hand_repulsor_housing", "Estrutura da manopla", "Gauntlet frame", carcaca_mao),
    ("foot_repulsor_housing", "Estrutura da bota", "Boot frame", carcaca_pe),
    ("repulsor_coil", "Bobina do repulsor", "Repulsor coil", bobina),
    ("stabilizer", "Estabilizador", "Stabilizer", estabilizador),
    ("emitter_lens", "Lente emissora", "Emitter lens", lente),
    ("heat_sink", "Dissipador de calor", "Heat sink", dissipador),
    ("cooling_fan", "Microventoinha", "Cooling fan", ventoinha),
    ("control_board", "Placa de controle", "Control board", placa),
    ("controller_chip", "Chip controlador", "Controller chip", chip),
    ("capacitor", "Capacitor", "Capacitor", capacitor),
    ("connector", "Conector", "Connector", conector),
    ("wire_plug", "Plugue de fio", "Wire plug", plugue),
    ("battery_cell", "Célula de bateria", "Battery cell", bateria),
    ("mounting_clamp", "Presilha de fixação", "Mounting clamp", presilha),
    ("finger_assembly", "Dedos articulados", "Finger assembly", dedos),
    ("forearm_plate", "Placa do antebraço", "Forearm plate", placa_antebraco),
    ("boot_shell", "Casco do pé", "Boot shell", casco_pe),
    ("shin_plate", "Placa da canela", "Shin plate", placa_canela),
    ("solder_wire", "Estanho", "Solder wire", estanho),
    ("solder_flux", "Fluxo de solda", "Solder flux", fluxo),
    ("copper_wire", "Fio de cobre", "Copper wire", fio),
    ("heat_shrink_tube", "Tubo termo-retrátil", "Heat shrink tube", termo),
    ("screws", "Parafusos", "Screws", parafusos),
    ("screwdriver", "Chave de fenda", "Screwdriver", chave_fenda),
    ("wrench", "Chave de boca", "Wrench", chave_boca),
    ("wire_cutter", "Alicate de corte", "Wire cutter", alicate_corte),
    ("wire_stripper", "Desencapador de fios", "Wire stripper", desencapador),
    ("tweezers", "Pinça", "Tweezers", pinca),
    ("magnifier", "Lupa", "Magnifier", lupa),
    ("multimeter", "Multímetro", "Multimeter", multimetro),
    ("desolder_pump", "Sugador de solda", "Desoldering pump", sugador),
]

EXTRAS = {
    "screen.tonydeferro.closeup.hint_wire": ("Clique no copinho de saída do fio · Botão direito: cancela · Esc: solta", "Click the cup the wire starts from · Right click: cancel · Esc: let go"),
    "screen.tonydeferro.closeup.hint_wire_end": ("Agora clique no copinho de chegada · Botão direito: cancela", "Now click the cup the wire goes to · Right click: cancel"),
    "screen.tonydeferro.closeup.hint_cutter": ("Clique no fio: corta do rolo · Na ponta: apara · No meio: tira o fio", "Click the wire: cut it off the reel · On an end: trim · In the middle: remove"),
    "screen.tonydeferro.closeup.hint_stripper": ("Segure o esquerdo na ponta do fio: puxa a capa (de 4 a 7 mm)", "Hold left click on a wire end: pull the insulation (4 to 7 mm)"),
    "screen.tonydeferro.closeup.hint_tube": ("Clique na ponta: enfia o tubo (antes de soldar) · Depois de soldar: passa por cima", "Click an end: slide the tube on (before soldering) · After soldering: over the joint"),
    "screen.tonydeferro.closeup.hint_heat_gun": ("Segure o esquerdo no tubo: encolhe · Sem exagero: queima", "Hold left click on the tube: shrink it · Don't overdo it: it burns"),
    "screen.tonydeferro.solder.tool.4": ("Fio vermelho (+)", "Red wire (+)"),
    "screen.tonydeferro.solder.tool.5": ("Fio preto (−)", "Black wire (−)"),
    "screen.tonydeferro.solder.tool.6": ("Alicate de corte", "Wire cutter"),
    "screen.tonydeferro.solder.tool.7": ("Desencapador", "Wire stripper"),
    "screen.tonydeferro.solder.tool.8": ("Tubo termo-retrátil", "Heat shrink tube"),
    "screen.tonydeferro.solder.tool.9": ("Soprador térmico", "Heat gun"),
    "screen.tonydeferro.solder.tool_hint.4": ("Atalho 5: clique na saída e depois na chegada", "Key 5: click the start, then the end"),
    "screen.tonydeferro.solder.tool_hint.5": ("Atalho 6: clique na saída e depois na chegada", "Key 6: click the start, then the end"),
    "screen.tonydeferro.solder.tool_hint.6": ("Atalho 7: corta do rolo, apara a ponta ou tira o fio", "Key 7: cut off the reel, trim an end or remove the wire"),
    "screen.tonydeferro.solder.tool_hint.7": ("Atalho 8: segure na ponta para puxar a capa", "Key 8: hold on an end to pull the insulation"),
    "screen.tonydeferro.solder.tool_hint.8": ("Atalho 9: enfie antes de soldar, passe por cima depois", "Key 9: slide it on before soldering, over the joint after"),
    "screen.tonydeferro.solder.tool_hint.9": ("Atalho 0: segure no tubo para encolher", "Key 0: hold on the tube to shrink it"),
    "screen.tonydeferro.wire.coil_tabs": ("Terminais da bobina", "Coil terminals"),
    "screen.tonydeferro.wire.pole.0": ("Copinho + (fio vermelho)", "+ cup (red wire)"),
    "screen.tonydeferro.wire.pole.1": ("Copinho − (fio preto)", "− cup (black wire)"),
    "screen.tonydeferro.wire.red": ("Fio vermelho", "Red wire"),
    "screen.tonydeferro.wire.black": ("Fio preto", "Black wire"),
    "screen.tonydeferro.wire.on_reel": ("Ainda preso no rolo: corte com o alicate (7)", "Still on the reel: cut it with the cutter (7)"),
    "screen.tonydeferro.wire.middle": ("Alicate aqui: tira o fio inteiro", "Cutter here: removes the whole wire"),
    "screen.tonydeferro.wire.strip.none": ("Com a capa: desencape (8)", "Still insulated: strip it (8)"),
    "screen.tonydeferro.wire.strip.short": ("Pouco cobre: %s mm", "Too little copper: %s mm"),
    "screen.tonydeferro.wire.strip.good": ("Desencapado: %s mm", "Stripped: %s mm"),
    "screen.tonydeferro.wire.strip.long": ("Cobre demais: %s mm, encosta no copinho vizinho (curto!)", "Too much copper: %s mm, it touches the next cup (short!)"),
    "screen.tonydeferro.wire.tube.none": ("Sem tubo termo-retrátil", "No heat shrink tube"),
    "screen.tonydeferro.wire.tube.parked": ("Tubo enfiado, esperando a solda", "Tube on the wire, waiting for the joint"),
    "screen.tonydeferro.wire.tube.stuck": ("Tubo encolhido longe da solda", "Tube shrunk away from the joint"),
    "screen.tonydeferro.wire.tube.loose": ("Tubo por cima, ainda frouxo", "Tube over the joint, still loose"),
    "screen.tonydeferro.wire.tube.done": ("Tubo encolhido: isolado", "Tube shrunk: insulated"),
    "screen.tonydeferro.wire.tube.burnt": ("Tubo queimado", "Burnt tube"),
    "screen.tonydeferro.wire.stripped": ("Desencapado: %s mm", "Stripped: %s mm"),
    "screen.tonydeferro.wire.shrinking": ("Tubo encolhido: %s%%", "Tube shrunk: %s%%"),
    "screen.tonydeferro.wire.burning": ("Queimando", "Burning"),
    "message.tonydeferro.wire.no_heat_gun": ("Coloque o soprador térmico perto da mesa (até 2 blocos)", "Place the heat gun near the table (up to 2 blocks)"),
    "message.tonydeferro.wire.started": ("O fio sai deste copinho: agora clique no de chegada", "The wire starts here: now click where it goes"),
    "message.tonydeferro.wire.laid": ("Fio estendido. A outra ponta ainda está no rolo: corte com o alicate (7)", "Wire laid. The other end is still on the reel: cut it with the cutter (7)"),
    "message.tonydeferro.wire.cut": ("Fio cortado do rolo", "Wire cut off the reel"),
    "message.tonydeferro.wire.trim": ("Ponta aparada: o fio ficou um pouco mais curto", "End trimmed: the wire is a bit shorter"),
    "message.tonydeferro.wire.remove": ("Fio retirado", "Wire removed"),
    "message.tonydeferro.wire.tube_parked": ("Tubo enfiado no fio. Solde a ponta e clique de novo para passar o tubo por cima", "Tube slid onto the wire. Solder the end, then click again to slide it over the joint"),
    "message.tonydeferro.wire.tube_over": ("Tubo por cima da solda: agora encolha com o soprador (0)", "Tube over the joint: now shrink it with the heat gun (0)"),
    "message.tonydeferro.wire.strip.none": ("A capa não saiu", "The insulation didn't come off"),
    "message.tonydeferro.wire.strip.short": ("Pouco cobre (%s mm): a solda pode não pegar. Desencape mais", "Too little copper (%s mm): the solder may not take. Strip more"),
    "message.tonydeferro.wire.strip.good": ("Desencapado no ponto: %s mm", "Stripped just right: %s mm"),
    "message.tonydeferro.wire.strip.long": ("Cobre demais (%s mm): vai ficar cobre aparecendo. Apare a ponta com o alicate e refaça", "Too much copper (%s mm): bare copper will show. Trim the end and strip it again"),
    "message.tonydeferro.wire.shrink.loose": ("Tubo ainda frouxo: esquente mais", "The tube is still loose: heat it more"),
    "message.tonydeferro.wire.shrink.good": ("Tubo encolhido: a solda ficou isolada", "Tube shrunk: the joint is insulated"),
    "message.tonydeferro.wire.shrink.parked": ("Tubo encolhido longe da solda: ela ficou descoberta", "The tube shrank away from the joint: it's left bare"),
    "message.tonydeferro.wire.shrink.burnt": ("Tubo queimado: calor demais", "Burnt tube: too much heat"),
    "message.tonydeferro.wire.insulated": ("Solda fria: a capa do fio derreteu no copinho. Desencape a ponta antes de soldar", "Cold joint: the insulation melted in the cup. Strip the end before soldering"),
    "message.tonydeferro.wire.short_copper": ("Solda fria: pouco cobre desencapado. Desencape mais a ponta", "Cold joint: too little bare copper. Strip the end more"),
    "message.tonydeferro.wire.problem.ok": ("Feito", "Done"),
    "message.tonydeferro.wire.problem.not_terminal": ("O fio só vai nos copinhos dos plugues e dos terminais da bobina", "Wires only go in the plug cups and the coil terminals"),
    "message.tonydeferro.wire.problem.same_pin": ("As duas pontas no mesmo copinho?", "Both ends in the same cup?"),
    "message.tonydeferro.wire.problem.taken": ("Este copinho já tem fio", "This cup already has a wire"),
    "message.tonydeferro.wire.problem.on_reel": ("Esta ponta ainda está presa no rolo: corte com o alicate (7)", "This end is still on the reel: cut it with the cutter (7)"),
    "message.tonydeferro.wire.problem.soldered": ("Esta ponta está soldada: dessolde antes", "This end is soldered: desolder it first"),
    "message.tonydeferro.wire.problem.too_short": ("Curto demais: aparar mais não deixa o fio alcançar", "Too short: trimming more and the wire won't reach"),
    "message.tonydeferro.wire.problem.no_tube": ("Esta ponta não tem tubo termo-retrátil", "This end has no heat shrink tube"),
    "message.tonydeferro.wire.problem.tube_stuck": ("O tubo já encolheu aqui e não desliza mais. Tire o fio e refaça", "The tube already shrank here and won't slide. Remove the wire and redo it"),
    "message.tonydeferro.wire.problem.solder_first": ("Solde a ponta primeiro; depois o tubo passa por cima da solda", "Solder the end first; then the tube goes over the joint"),
    "message.tonydeferro.wire.problem.already": ("Já está feito", "Already done"),
    "message.tonydeferro.board.wired": ("Tem fio neste plugue: tire o fio antes (alicate no meio dele)", "This plug has a wire: remove the wire first (cutter in its middle)"),
    "message.tonydeferro.board.plugged": ("Tem um plugue neste conector: tire o plugue antes", "There is a plug in this connector: remove it first"),
    "message.tonydeferro.board.needs_connector": ("O plugue entra num conector: encaixe o conector antes", "The plug goes into a connector: fit the connector first"),
    "message.tonydeferro.board.has_wires": ("%s tem fio nos terminais: dessolde e tire o fio antes", "%s has wires on its terminals: desolder and remove them first"),
    "screen.tonydeferro.closeup.hint_solder": ("Segure o esquerdo numa perninha: esquenta · Espaço: estanho · 4: limpa a ponta · Esc: solta", "Hold left click on a pin: heat · Space: solder · 4: clean tip · Esc: let go"),
    "screen.tonydeferro.closeup.hint_pump": ("Segure o esquerdo na solda: derrete · Espaço: suga · Esc: solta", "Hold left click on a joint: melt · Space: pump · Esc: let go"),
    "screen.tonydeferro.closeup.hint_flux": ("Clique numa perninha para passar fluxo · Esc solta", "Click a pin to apply flux · Esc lets go"),
    "screen.tonydeferro.solder.tool.0": ("Ferro + estanho", "Iron + solder"),
    "screen.tonydeferro.solder.tool.1": ("Ferro + sugador", "Iron + desoldering pump"),
    "screen.tonydeferro.solder.tool.2": ("Fluxo", "Flux"),
    "screen.tonydeferro.solder.tool.3": ("Esponja", "Sponge"),
    "screen.tonydeferro.solder.tool_hint.0": ("Atalho 1: esquerdo esquenta, espaço põe estanho", "Key 1: left click heats, space feeds solder"),
    "screen.tonydeferro.solder.tool_hint.1": ("Atalho 2: esquerdo derrete, espaço suga", "Key 2: left click melts, space sucks"),
    "screen.tonydeferro.solder.tool_hint.2": ("Atalho 3: a solda pega mais fácil e fica brilhante", "Key 3: solder flows easier and shinier"),
    "screen.tonydeferro.solder.tool_hint.3": ("Atalho 4: limpa a ponta do ferro", "Key 4: cleans the iron tip"),
    "screen.tonydeferro.solder.joint_temp": ("Perninha: %s °C", "Pin: %s °C"),
    "screen.tonydeferro.solder.amount": ("Estanho", "Solder"),
    "screen.tonydeferro.solder.has_flux": ("Com fluxo", "Fluxed"),
    "screen.tonydeferro.solder.state.none": ("Sem solda", "Not soldered"),
    "screen.tonydeferro.solder.state.good": ("Solda boa", "Good joint"),
    "screen.tonydeferro.solder.state.cold": ("Solda fria", "Cold joint"),
    "screen.tonydeferro.solder.state.burnt": ("Solda queimada", "Burnt joint"),
    "screen.tonydeferro.solder.state.little": ("Pouco estanho", "Not enough solder"),
    "screen.tonydeferro.solder.state.excess": ("Estanho demais", "Too much solder"),
    "screen.tonydeferro.solder.state.bridge": ("Ponte de estanho (curto!)", "Solder bridge (short!)"),
    "screen.tonydeferro.solder.tip.clean": ("Ponta: limpa", "Tip: clean"),
    "screen.tonydeferro.solder.tip.dirty": ("Ponta: um pouco suja", "Tip: a bit dirty"),
    "screen.tonydeferro.solder.tip.very_dirty": ("Ponta suja: limpe (tecla 4)", "Dirty tip: clean it (key 4)"),
    "screen.tonydeferro.solder.tip.oxidized": ("Ponta oxidada! Limpe (4)", "Oxidized tip! Clean it (4)"),
    "screen.tonydeferro.solder.no_station_short": ("Coloque a estação de solda perto da mesa", "Place the soldering station near the table"),
    "message.tonydeferro.solder.good": ("Solda boa: brilhante e em forma de cone", "Good joint: shiny and cone-shaped"),
    "message.tonydeferro.solder.cold": ("Solda fria: o estanho caiu antes de a perninha esquentar. Passe fluxo e reaqueça", "Cold joint: the solder landed before the pin was hot. Add flux and reheat it"),
    "message.tonydeferro.solder.burnt": ("Solda queimada: quente demais ou tempo demais. O componente pode ter estragado", "Burnt joint: too hot or too long. The component may be damaged"),
    "message.tonydeferro.solder.little": ("Pouco estanho: a perninha não ficou coberta. Ponha mais", "Not enough solder: the pin isn't covered. Add more"),
    "message.tonydeferro.solder.excess": ("Estanho demais: virou uma bolota. Tire o excesso com o sugador", "Too much solder: it's a blob. Remove the excess with the pump"),
    "message.tonydeferro.solder.bridge": ("Ponte de estanho: encostou na perninha vizinha e deu curto! Use o sugador", "Solder bridge: it touched the next pin and shorted! Use the pump"),
    "message.tonydeferro.solder.none": ("Estanho sugado: perninha limpa", "Solder removed: the pin is clean"),
    "message.tonydeferro.solder.no_wire": ("Sem fio de estanho no inventário", "No solder wire in your inventory"),
    "message.tonydeferro.solder.cold_iron": ("O estanho não derrete: o ferro ainda está frio", "The solder won't melt: the iron is still cold"),
    "message.tonydeferro.solder.no_station": ("Coloque a estação de solda perto da mesa (até 2 blocos)", "Place the soldering station near the table (up to 2 blocks)"),
    "message.tonydeferro.solder.no_pump": ("Sem sugador de solda no inventário", "No desoldering pump in your inventory"),
    "message.tonydeferro.solder.not_molten": ("A solda ainda não derreteu: esquente mais antes de sugar", "The solder hasn't melted yet: heat it more before pumping"),
    "message.tonydeferro.solder.cleaned": ("Ponta limpa na esponja", "Tip cleaned on the sponge"),
    "message.tonydeferro.solder.fluxed": ("Fluxo passado na perninha", "Flux applied to the pin"),
    "message.tonydeferro.solder.missing": ("Falta no inventário: %s", "Missing from your inventory: %s"),
    "message.tonydeferro.board.soldered": ("Componente soldado: dessolde as perninhas antes de tirar", "The component is soldered: desolder its pins before removing it"),
    "itemGroup.tonydeferro.workshop": ("Tony de Ferro: Oficina", "Tony de Ferro: Workshop"),
    "commands.tonydeferro.kit": ("Kit da oficina entregue a %s jogador(es).", "Workshop kit given to %s player(s)."),
    "message.tonydeferro.workbench.title": ("Mesa de engenharia: equipamentos ligados", "Engineering table: connected equipment"),
    "message.tonydeferro.workbench.connected": ("✔ %s", "✔ %s"),
    "message.tonydeferro.workbench.missing": ("✘ %s (falta colocar perto da mesa)", "✘ %s (place it near the table)"),
    "message.tonydeferro.workbench.blocked_above": ("Não dá para pôr blocos em cima da mesa: atrapalham a montagem",
                                                    "You can't place blocks on top of the table: they get in the way of the assembly"),
    "message.tonydeferro.workbench.confirm_break": ("%s: tem certeza que quer quebrar? Bata de novo para quebrar",
                                                    "%s: are you sure you want to break it? Hit it again to break it"),
    "message.tonydeferro.equipment.linked": ("%s ligado à mesa", "%s connected to the table"),
    "message.tonydeferro.equipment.no_bench": ("%s sem mesa por perto (até %s blocos)", "%s has no table nearby (up to %s blocks)"),
    "area.tonydeferro.hand_left": ("Manopla esquerda", "Left gauntlet"),
    "area.tonydeferro.hand_right": ("Manopla direita", "Right gauntlet"),
    "area.tonydeferro.foot_left": ("Bota esquerda", "Left boot"),
    "area.tonydeferro.foot_right": ("Bota direita", "Right boot"),
    "screen.tonydeferro.closeup.hint": ("Arraste para girar · Roda aproxima · Clique numa peça para chegar perto · Esc volta",
                                        "Drag to orbit · Scroll to zoom · Click a part to get closer · Esc goes back"),
    "screen.tonydeferro.closeup.hint_item": ("Clique num encaixe azul (na placa, na bateria ou num conector) · Botão direito ou Esc solta",
                                             "Click a blue socket (on the board or the battery) · Right click or Esc lets go"),
    "screen.tonydeferro.closeup.remove": ("Botão direito: tirar", "Right click: remove"),
    "message.tonydeferro.board.needs_host": ("Este membro ainda não tem: %s", "This limb is still missing: %s"),
    "message.tonydeferro.board.covered": ("%s está por cima: tire antes", "%s is in the way: remove it first"),
    "message.tonydeferro.board.busy": ("Não dá para mexer aí agora", "You can't work there right now"),
    "message.tonydeferro.board.has_parts": ("%s tem componentes: tire-os antes", "%s has components on it: remove them first"),
    "message.tonydeferro.assembly.needs_board": ("Este membro ainda não tem placa de controle", "This limb has no control board yet"),
    "commands.tonydeferro.closeup.invalid": ("Não há mesa nesse lugar ou o membro não existe",
                                             "There is no table there or the limb does not exist"),
    "message.tonydeferro.assembly.soldered": ("%s está soldado: dessolde antes", "%s is soldered: desolder it first"),
    "message.tonydeferro.assembly.installed": ("Encaixado: %s", "Fitted: %s"),
    "message.tonydeferro.assembly.removed": ("Retirado: %s", "Removed: %s"),
    "message.tonydeferro.assembly.needs_housing": ("Coloque primeiro a estrutura deste membro na mesa",
                                                   "Place this limb's frame on the table first"),
    "message.tonydeferro.assembly.not_in_project": ("%s não faz parte deste projeto", "%s is not part of this project"),
    "message.tonydeferro.assembly.full": ("Não há mais lugar para %s", "There is no room left for %s"),
    "message.tonydeferro.assembly.covered": ("%2$s está no caminho: tire antes de mexer em %1$s",
                                             "%2$s is in the way: remove it before touching %1$s"),
    "message.tonydeferro.assembly.no_support": ("%s precisa de algo embaixo para se apoiar", "%s needs something underneath to rest on"),
    "message.tonydeferro.assembly.holds_others": ("%s está segurando %s: tire antes", "%s is holding %s: remove it first"),
    # Etapa 8: fonte de bancada e multímetro.
    "screen.tonydeferro.solder.tool.10": ("Multímetro", "Multimeter"),
    "screen.tonydeferro.solder.tool.11": ("Garras da fonte", "Power supply clips"),
    "screen.tonydeferro.solder.tool_hint.10": ("Atalho M: mede tensão, resistência e continuidade", "Key M: measures voltage, resistance and continuity"),
    "screen.tonydeferro.solder.tool_hint.11": ("Atalho F: prende os cabos da fonte de bancada", "Key F: clips the bench power supply leads on"),
    "screen.tonydeferro.closeup.hint_multimeter": ("Clique: ponta vermelha, depois a preta · Botão direito: tira as pontas",
                                                   "Click: red probe, then black · Right click: lift the probes"),
    "screen.tonydeferro.closeup.hint_clips": ("Clique: garra vermelha, depois a preta · Botão direito numa garra: solta",
                                              "Click: red clip, then black · Right click on a clip: release it"),
    "screen.tonydeferro.supply.on": ("Ligada", "On"),
    "screen.tonydeferro.supply.off": ("Desligada", "Off"),
    "screen.tonydeferro.supply.volts": ("Tensão: %s", "Voltage: %s"),
    "screen.tonydeferro.supply.amps": ("Limite: %s", "Limit: %s"),
    "screen.tonydeferro.supply.turn_on": ("Ligar a saída", "Turn output on"),
    "screen.tonydeferro.supply.turn_off": ("Desligar a saída", "Turn output off"),
    "screen.tonydeferro.supply.no_clips": ("Garras soltas (tecla F)", "Clips loose (key F)"),
    "screen.tonydeferro.supply.elsewhere": ("Garras em outro membro", "Clips on another limb"),
    "screen.tonydeferro.supply.ready": ("Garras presas: ligue a saída", "Clips on: turn the output on"),
    "screen.tonydeferro.supply.cv": ("%s V · %s A", "%s V · %s A"),
    "screen.tonydeferro.supply.cc": ("%s V · %s A · LIMITANDO (saída real)", "%s V · %s A · LIMITING (real output)"),
    "screen.tonydeferro.meter.none": ("no ar", "not touching"),
    "screen.tonydeferro.coil.unstable": ("Bobina: %s%% · tremendo (sem estabilizador)", "Coil: %s%% · flickering (no stabilizer)"),
    "screen.tonydeferro.coil.steady": ("Bobina: %s%% · estável", "Coil: %s%% · steady"),
    "screen.tonydeferro.coil.push": ("Bobina: %s%% · disparando!", "Coil: %s%% · firing!"),
    "screen.tonydeferro.console.no_battery": ("Sem bateria", "No battery"),
    "screen.tonydeferro.console.battery_dead": ("Bateria estufada", "Battery swollen"),
    "screen.tonydeferro.console.battery": ("Bateria %s%%", "Battery %s%%"),
    "screen.tonydeferro.console.power": ("Potência: %s%%", "Power: %s%%"),
    "screen.tonydeferro.console.overdrive": ("SOBRECARGA %s%%", "OVERDRIVE %s%%"),
    "screen.tonydeferro.console.fire": ("DISPARAR", "FIRE"),
    "screen.tonydeferro.console.unplugged": ("Cabo solto (tecla C)", "Cable unplugged (key C)"),
    # Etapa 11: o repulsor no corpo.
    "item.tonydeferro.gauntlet_repulsor": ("Repulsor de mão", "Hand repulsor"),
    "item.tonydeferro.boot_repulsor": ("Repulsor de pé", "Foot repulsor"),
    "item.tonydeferro.repulsor.burnt": ("Tem peça queimada: ponha na mesa e troque", "Something is burnt: put it on the table and replace it"),
    "item.tonydeferro.repulsor.hint_hand": ("Botão direito segurado: dispara · Shift + botão direito: veste na mão (traje: tecla J)",
                                            "Hold right click: fire · Shift + right click: wear it on the hand (suit: J key)"),
    "item.tonydeferro.repulsor.hint_boot": ("Botão direito: veste no pé (traje: tecla J) · voo na próxima etapa",
                                            "Right click: wear it on the foot (suit: J key) · flight comes next"),
    "screen.tonydeferro.suit": ("Traje", "Suit"),
    "screen.tonydeferro.suit.hand_right": ("Mão dir.", "Right hand"),
    "screen.tonydeferro.suit.hand_left": ("Mão esq.", "Left hand"),
    "screen.tonydeferro.suit.foot_right": ("Pé dir.", "Right foot"),
    "screen.tonydeferro.suit.foot_left": ("Pé esq.", "Left foot"),
    "key.categories.tonydeferro": ("Tony de Ferro", "Tony de Ferro"),
    "key.tonydeferro.suit": ("Abrir o traje", "Open the suit"),
    "key.tonydeferro.fire": ("Disparar as mãos do traje (segurar)", "Fire the suit's hands (hold)"),
    "key.tonydeferro.power_up": ("Mais potência nas botas", "More boot power"),
    "key.tonydeferro.power_down": ("Menos potência nas botas", "Less boot power"),
    "message.tonydeferro.flight.power": ("Potência das botas: %s%%", "Boot power: %s%%"),
    "screen.tonydeferro.hud.boots": ("Botas: %s%% (pule e segure espaço para voar)", "Boots: %s%% (jump and hold space to fly)"),
    "screen.tonydeferro.hud.flying": ("Voando: potência %s%% · pulsos %s%%", "Flying: power %s%% · pulses %s%%"),
    "message.tonydeferro.crash.coil": ("Batida! A bobina de %s rachou", "Crash! The coil of %s cracked"),
    "message.tonydeferro.crash.chip": ("Batida! O chip de %s soltou da placa", "Crash! The chip of %s came loose"),
    "message.tonydeferro.crash.battery": ("Batida! A bateria de %s amassou", "Crash! The battery of %s got dented"),
    "message.tonydeferro.crash.wire": ("Batida! Um fio de %s arrebentou", "Crash! A wire of %s snapped"),
    "screen.tonydeferro.hud.repulsor": ("%s: %s", "%s: %s"),
    "message.tonydeferro.repulsor.clamped": ("Solte as presilhas antes: elas prendem o membro na mesa", "Remove the clamps first: they hold the limb to the table"),
    "message.tonydeferro.repulsor.taken": ("%s tirado da mesa", "%s taken off the table"),
    "message.tonydeferro.repulsor.placed": ("%s de volta na mesa", "%s back on the table"),
    "message.tonydeferro.repulsor.no_room": ("Não há área vazia para o %s: libere uma na mesa", "No empty area for the %s: clear one on the table"),
    "screen.tonydeferro.console.cable": ("Cabo: %s", "Cable: %s"),
    "screen.tonydeferro.console.no_signal": ("Cabo: %s · sem sinal!", "Cable: %s · no signal!"),
    "screen.tonydeferro.solder.tool.12": ("Cabo do painel de testes", "Test console cable"),
    "screen.tonydeferro.solder.tool_hint.12": ("Atalho C: liga o painel no conector de controle da placa", "Key C: plug the console into the board's control connector"),
    "screen.tonydeferro.closeup.hint_cable": ("Clique no conector de controle da placa: liga o cabo · Botão direito: solta",
                                              "Click the board's control connector: plug the cable · Right click: unplug"),
    "message.tonydeferro.console.missing": ("Coloque o painel de testes perto da mesa (até 2 blocos)", "Place the test console near the table (up to 2 blocks)"),
    "message.tonydeferro.console.needs_connector": ("O cabo do painel entra no conector de controle (o da borda da placa)",
                                                   "The console cable goes into the control connector (on the board's edge)"),
    "message.tonydeferro.console.plugged": ("Cabo do painel ligado em: %s", "Console cable plugged into: %s"),
    "message.tonydeferro.console.unplugged": ("Cabo do painel solto", "Console cable unplugged"),
    "message.tonydeferro.console.no_cable": ("Ligue o cabo do painel numa placa antes (tecla C)", "Plug the console cable into a board first (key C)"),
    "screen.tonydeferro.console.stop": ("PARAR O DISPARO", "STOP FIRING"),
    "message.tonydeferro.clamps": ("As presilhas estão cedendo! O coice é forte demais para elas", "The clamps are giving way! The recoil is too strong"),
    "message.tonydeferro.meter.red": ("Ponta vermelha em %s", "Red probe on %s"),
    "message.tonydeferro.meter.black": ("Ponta preta em %s", "Black probe on %s"),
    "message.tonydeferro.supply.missing": ("Coloque a fonte de bancada perto da mesa (até 2 blocos)",
                                           "Place the bench power supply near the table (up to 2 blocks)"),
    "message.tonydeferro.supply.clipped_red": ("Garra vermelha (+) em %s", "Red clip (+) on %s"),
    "message.tonydeferro.supply.clipped_black": ("Garra preta (−) em %s", "Black clip (−) on %s"),
    "message.tonydeferro.supply.already": ("Já tem uma garra aqui: botão direito para soltar", "There is a clip here already: right click to release it"),
    "message.tonydeferro.supply.both": ("As duas garras já estão presas: botão direito numa delas para soltar",
                                        "Both clips are on: right click one of them to release it"),
    # Peças queimadas por exagero.
    "message.tonydeferro.burn.coil": ("A bobina queimou! Potência demais: tire e ponha outra", "The coil burned out! Too much power: replace it"),
    "message.tonydeferro.burn.chip": ("O chip estourou! Tensão demais (ou entrando pela saída da placa)",
                                      "The chip blew! Too much voltage (or fed through the board's output)"),
    "message.tonydeferro.burn.cap": ("Um capacitor estourou! Tensão demais nas perninhas dele", "A capacitor burst! Too much voltage on its legs"),
    "message.tonydeferro.burn.wire": ("Um fio derreteu! Corrente demais passando por ele", "A wire melted! Too much current through it"),
    "message.tonydeferro.burn.battery": ("A bateria estufou! Curto-circuito: corrente demais saindo dela", "The battery swelled up! Short circuit: too much current"),
    "message.tonydeferro.short": ("Curto-circuito! Cobre exposto encostando no copinho vizinho", "Short circuit! Bare copper touching the next cup"),
    "message.tonydeferro.assembly.discarded": ("%s queimada foi para o lixo", "Burnt %s thrown away"),
    "screen.tonydeferro.burnt": ("Queimado: dessolde e troque", "Burnt: desolder and replace it"),
    "screen.tonydeferro.burnt_part": ("Queimada: tire e ponha outra", "Burnt: remove it and fit a new one"),
    "screen.tonydeferro.wire.melted": ("Capa derretida: o fio abriu (tire e passe outro)", "Insulation melted: the wire is open (replace it)"),
}


# ---------------------------------------------------------------- blocos

def textura(nome, desenho):
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    desenho(ImageDraw.Draw(img))
    pasta = ASSETS / "textures/block"
    pasta.mkdir(parents=True, exist_ok=True)
    img.save(pasta / f"{nome}.png")


def tx_tampo(d):
    d.rectangle((0, 0, 15, 15), fill=(58, 62, 70))
    for i in range(0, 16, 4):
        d.line((i, 0, i, 15), fill=(72, 77, 86))
        d.line((0, i, 15, i), fill=(72, 77, 86))


def tx_lateral(d):
    d.rectangle((0, 0, 15, 15), fill=(126, 132, 140))
    d.rectangle((0, 6, 15, 9), fill=VERMELHO)
    for x in (2, 13):
        d.point((x, 2), fill=ACO_CLARO)
        d.point((x, 13), fill=ACO_CLARO)


def tx_perna(d):
    d.rectangle((0, 0, 15, 15), fill=(70, 74, 82))
    for y in range(0, 16, 3):
        d.line((0, y, 15, y), fill=(84, 89, 98))


def tx_caixa(d):
    d.rectangle((0, 0, 15, 15), fill=(52, 55, 62))
    d.rectangle((0, 0, 15, 15), outline=(40, 42, 48))
    for y in (4, 8, 12):
        d.line((2, y, 13, y), fill=(64, 68, 76))


def tx_solda_frente(d):
    tx_caixa(d)
    d.rectangle((2, 3, 9, 7), fill=(20, 8, 8))
    for x in (3, 5, 7):
        d.rectangle((x, 4, x + 1, 6), fill=(255, 60, 40))
    d.ellipse((10, 3, 14, 7), fill=ACO, outline=PRETO)
    d.rectangle((3, 10, 6, 12), fill=AMARELO)
    d.ellipse((10, 9, 13, 12), fill=PRETO)


def tx_ferro(d):
    d.rectangle((0, 0, 15, 15), fill=ACO)
    for y in range(0, 16, 2):
        d.line((0, y, 15, y), fill=ACO_CLARO)


def tx_soprador(d):
    d.rectangle((0, 0, 15, 15), fill=(230, 120, 30))
    d.rectangle((0, 0, 15, 3), fill=PRETO)
    d.rectangle((0, 12, 15, 15), fill=PRETO)
    for x in range(3, 14, 3):
        d.line((x, 5, x, 10), fill=(150, 70, 15))


def tx_bocal(d):
    d.rectangle((0, 0, 15, 15), fill=ACO_CLARO)
    d.ellipse((4, 4, 11, 11), fill=PRETO)
    d.ellipse((6, 6, 9, 9), fill=(255, 120, 40))


def tx_fonte_frente(d):
    d.rectangle((0, 0, 15, 15), fill=(60, 70, 90))
    d.rectangle((1, 2, 7, 6), fill=(10, 30, 10))
    d.rectangle((8, 2, 14, 6), fill=(10, 30, 10))
    for x in (2, 4, 9, 11):
        d.rectangle((x, 3, x, 5), fill=(80, 255, 120))
    d.ellipse((2, 8, 5, 11), fill=ACO, outline=PRETO)
    d.ellipse((10, 8, 13, 11), fill=ACO, outline=PRETO)
    d.rectangle((3, 13, 4, 14), fill=VERMELHO)
    d.rectangle((11, 13, 12, 14), fill=PRETO)


def tx_painel_frente(d):
    """Painel de testes: visor da potência, o botão vermelho grande de disparo e a chave de segurança."""
    d.rectangle((0, 0, 15, 15), fill=(60, 70, 90))
    d.rectangle((1, 1, 14, 5), fill=(10, 30, 10))
    d.rectangle((2, 3, 9, 3), fill=(80, 255, 120))
    d.ellipse((2, 7, 9, 14), fill=(110, 20, 20), outline=PRETO)
    d.ellipse((3, 8, 8, 13), fill=VERMELHO)
    d.rectangle((11, 8, 13, 13), fill=(230, 190, 40))
    d.rectangle((12, 9, 12, 12), fill=PRETO)


def tx_fonte_lado(d):
    d.rectangle((0, 0, 15, 15), fill=(60, 70, 90))
    for y in range(3, 14, 2):
        d.line((3, y, 12, y), fill=(40, 46, 60))


def uv(face, de, ate):
    x1, y1, z1 = de
    x2, y2, z2 = ate
    if face in ("north", "south"):
        return [x1, 16 - y2, x2, 16 - y1]
    if face in ("east", "west"):
        return [z1, 16 - y2, z2, 16 - y1]
    return [x1, z1, x2, z2]


def cubo(de, ate, tex, faces=None):
    """Um cubo do modelo; `faces` troca a textura de faces específicas (ex.: {"north": "#frente"})."""
    faces = faces or {}
    return {"from": list(de), "to": list(ate), "faces": {
        f: {"texture": faces.get(f, tex), "uv": uv(f, de, ate)}
        for f in ("north", "south", "east", "west", "up", "down")}}


def modelo_bloco(nome, texturas, elementos):
    pasta = ASSETS / "models/block"
    pasta.mkdir(parents=True, exist_ok=True)
    texturas = {k: f"tonydeferro:block/{v}" for k, v in texturas.items()}
    (pasta / f"{nome}.json").write_text(json.dumps(
        {"parent": "minecraft:block/block", "textures": texturas, "elements": elementos}, indent=2) + "\n")


TAMPO = cubo((0, 12, 0), (16, 15, 16), "#lateral", {"up": "#tampo", "down": "#perna"})
SAIA_NORTE = cubo((0, 9, 0), (16, 12, 1), "#lateral")
SAIA_OESTE = cubo((0, 9, 0), (1, 12, 16), "#lateral")
PERNA = cubo((1, 0, 1), (4, 12, 4), "#perna")
PRATELEIRA = cubo((0, 3, 0), (16, 4, 16), "#perna")


def celula_mesa(col, linha):
    """Modelo e giro (graus) de uma célula da mesa 4x3 virada para o norte (coluna 0..3, fileira 0..2)."""
    canto = {(0, 0): 0, (3, 0): 90, (3, 2): 180, (0, 2): 270}
    if (col, linha) in canto:
        return "workbench_corner", canto[(col, linha)]
    if linha == 0:
        return "workbench_edge", 0
    if col == 3:
        return "workbench_edge", 90
    if linha == 2:
        return "workbench_edge", 180
    if col == 0:
        return "workbench_edge", 270
    return "workbench_middle", 0


def blocos():
    # Textura branca: os cubos provisórios das peças montadas e o holograma são pintados pela cor do vértice.
    (ASSETS / "textures/misc").mkdir(parents=True, exist_ok=True)
    Image.new("RGBA", (16, 16), (255, 255, 255, 255)).save(ASSETS / "textures/misc/white.png")
    textura("workbench_top", tx_tampo)
    textura("workbench_side", tx_lateral)
    textura("workbench_leg", tx_perna)
    textura("equipment_case", tx_caixa)
    textura("soldering_station_front", tx_solda_frente)
    textura("soldering_iron", tx_ferro)
    textura("heat_gun", tx_soprador)
    textura("heat_gun_nozzle", tx_bocal)
    textura("power_supply_front", tx_fonte_frente)
    textura("power_supply_side", tx_fonte_lado)
    textura("test_console_front", tx_painel_frente)

    tex_bancada = {"tampo": "workbench_top", "lateral": "workbench_side", "perna": "workbench_leg", "particle": "workbench_side"}
    modelo_bloco("workbench_corner", tex_bancada, [TAMPO, SAIA_NORTE, SAIA_OESTE, PERNA, PRATELEIRA])
    modelo_bloco("workbench_edge", tex_bancada, [TAMPO, SAIA_NORTE, PRATELEIRA])
    modelo_bloco("workbench_middle", tex_bancada, [TAMPO, PRATELEIRA])
    for velho in ("workbench_foot", "workbench_head"):
        (ASSETS / f"models/block/{velho}.json").unlink(missing_ok=True)
    modelo_bloco("soldering_station", {"caixa": "equipment_case", "frente": "soldering_station_front",
                                       "ferro": "soldering_iron", "particle": "equipment_case"}, [
        cubo((3, 0, 3), (13, 6, 12), "#caixa", {"north": "#frente"}),
        cubo((10, 6, 8), (12, 7, 11), "#ferro"),
        cubo((10.5, 7, 9), (11.5, 11, 10), "#ferro"),
        cubo((4, 6, 9), (8, 7, 11), "#ferro"),
    ])
    modelo_bloco("heat_gun_station", {"corpo": "heat_gun", "bocal": "heat_gun_nozzle", "caixa": "equipment_case",
                                      "particle": "heat_gun"}, [
        cubo((4, 0, 4), (12, 2, 12), "#caixa"),
        cubo((6, 2, 7), (10, 6, 10), "#corpo"),
        cubo((6, 4, 3), (10, 8, 13), "#corpo"),
        cubo((7, 5, 1), (9, 7, 3), "#bocal"),
    ])
    modelo_bloco("test_console", {"frente": "test_console_front", "lado": "power_supply_side", "caixa": "equipment_case",
                                  "particle": "power_supply_side"}, [
        cubo((2, 0, 2), (14, 6, 14), "#caixa"),
        cubo((3, 6, 4), (13, 10, 12), "#lado", {"north": "#frente"}),
    ])
    modelo_bloco("bench_power_supply", {"frente": "power_supply_front", "lado": "power_supply_side",
                                        "particle": "power_supply_side"}, [
        cubo((2, 0, 3), (14, 8, 13), "#lado", {"north": "#frente"}),
    ])

    estados = ASSETS / "blockstates"
    estados.mkdir(parents=True, exist_ok=True)
    giro = {"north": 0, "east": 90, "south": 180, "west": 270}
    variantes = {}
    for col in range(4):
        for linha in range(3):
            modelo, base = celula_mesa(col, linha)
            for direcao, y in giro.items():
                total = (base + y) % 360
                variantes[f"col={col},facing={direcao},row={linha}"] = {
                    # uvlock: o tampo não gira junto com o bloco, então o quadriculado continua de um bloco para o outro.
                    "model": f"tonydeferro:block/{modelo}", "uvlock": True, **({"y": total} if total else {})}
    (estados / "workbench.json").write_text(json.dumps({"variants": variantes}, indent=2) + "\n")
    for nome in ("soldering_station", "heat_gun_station", "bench_power_supply", "test_console"):
        (estados / f"{nome}.json").write_text(json.dumps({"variants": {
            f"facing={d}": {"model": f"tonydeferro:block/{nome}", **({"y": y} if y else {})} for d, y in giro.items()}}, indent=2) + "\n")

    modelos_item = ASSETS / "models/item"
    (modelos_item / "workbench.json").write_text(json.dumps({"parent": "tonydeferro:block/workbench_corner"}, indent=2) + "\n")
    # Repulsores prontos: desenhados pelo próprio mod (as peças montadas), com o jeito de segurar de um bloco.
    segurar = {
        "gui": {"rotation": [30, 225, 0], "translation": [0, 0, 0], "scale": [0.625, 0.625, 0.625]},
        "ground": {"rotation": [0, 0, 0], "translation": [0, 3, 0], "scale": [0.25, 0.25, 0.25]},
        "fixed": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [0.5, 0.5, 0.5]},
        "thirdperson_righthand": {"rotation": [0, 0, 0], "translation": [0, 2.5, 1], "scale": [0.45, 0.45, 0.45]},
        "thirdperson_lefthand": {"rotation": [0, 0, 0], "translation": [0, 2.5, 1], "scale": [0.45, 0.45, 0.45]},
        "firstperson_righthand": {"rotation": [0, 90, 0], "translation": [2, 1, -1], "scale": [0.5, 0.5, 0.5]},
        "firstperson_lefthand": {"rotation": [0, 90, 0], "translation": [2, 1, -1], "scale": [0.5, 0.5, 0.5]},
    }
    for nome in ("gauntlet_repulsor", "boot_repulsor"):
        (modelos_item / f"{nome}.json").write_text(json.dumps(
            {"parent": "builtin/entity", "gui_light": "front", "display": segurar}, indent=2) + "\n")
    for nome in ("soldering_station", "heat_gun_station", "bench_power_supply", "test_console"):
        (modelos_item / f"{nome}.json").write_text(json.dumps({"parent": f"tonydeferro:block/{nome}"}, indent=2) + "\n")

    dados = RAIZ / "src/main/resources/data"
    drops = dados / "tonydeferro/loot_tables/blocks"
    drops.mkdir(parents=True, exist_ok=True)
    for nome in BLOCOS:
        pool = {"rolls": 1, "entries": [{"type": "minecraft:item", "name": f"tonydeferro:{nome}"}],
                "conditions": [{"condition": "minecraft:survives_explosion"}]}
        if nome == "workbench":
            # Quebrar um bloco destrói os outros 11 em cadeia, e cada um soltaria o item: só o principal solta.
            pool["conditions"].append({"condition": "minecraft:block_state_property", "block": "tonydeferro:workbench",
                                       "properties": {"col": "0", "row": "0"}})
        (drops / f"{nome}.json").write_text(json.dumps({"type": "minecraft:block", "pools": [pool]}, indent=2) + "\n")
    tag = dados / "minecraft/tags/blocks/mineable"
    tag.mkdir(parents=True, exist_ok=True)
    (tag / "pickaxe.json").write_text(json.dumps(
        {"replace": False, "values": [f"tonydeferro:{nome}" for nome in BLOCOS]}, indent=2) + "\n")


# id, nome em português, nome em inglês (mesma ordem de WorkshopBlocks.java)
BLOCOS = {
    "workbench": ("Mesa de engenharia", "Engineering table"),
    "soldering_station": ("Estação de solda", "Soldering station"),
    "heat_gun_station": ("Soprador térmico", "Heat gun"),
    "bench_power_supply": ("Fonte de bancada", "Bench power supply"),
    "test_console": ("Painel de testes", "Test console"),
}


def main():
    blocos()
    texturas = ASSETS / "textures/item"
    modelos = ASSETS / "models/item"
    texturas.mkdir(parents=True, exist_ok=True)
    modelos.mkdir(parents=True, exist_ok=True)
    pt, en = {}, {}
    for item_id, nome_pt, nome_en, desenho in ITENS:
        img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
        desenho(ImageDraw.Draw(img))
        img.save(texturas / f"{item_id}.png")
        modelo = "handheld" if desenho in SEGURADAS else "generated"
        (modelos / f"{item_id}.json").write_text(json.dumps(
            {"parent": f"minecraft:item/{modelo}", "textures": {"layer0": f"tonydeferro:item/{item_id}"}}, indent=2) + "\n")
        pt[f"item.tonydeferro.{item_id}"] = nome_pt
        en[f"item.tonydeferro.{item_id}"] = nome_en
    for bloco_id, (nome_pt, nome_en) in BLOCOS.items():
        pt[f"block.tonydeferro.{bloco_id}"] = nome_pt
        en[f"block.tonydeferro.{bloco_id}"] = nome_en
    for chave, (texto_pt, texto_en) in EXTRAS.items():
        pt[chave] = texto_pt
        en[chave] = texto_en
    lang = ASSETS / "lang"
    lang.mkdir(parents=True, exist_ok=True)
    (lang / "pt_br.json").write_text(json.dumps(pt, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    (lang / "en_us.json").write_text(json.dumps(en, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(f"{len(ITENS)} itens e {len(BLOCOS)} blocos gerados.")


if __name__ == "__main__":
    main()
