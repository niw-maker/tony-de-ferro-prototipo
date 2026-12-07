package br.tonydeferro;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class AssemblyTest {
    private static final String MOD = "tonydeferro:";
    private static final Assembly.Area HAND = Assembly.area("hand_left");
    private static final Assembly.Area FOOT = Assembly.area("foot_left");

    private static Set<String> installed(String... ids) {
        return new LinkedHashSet<>(List.of(ids));
    }

    @Test
    void todoProjetoPodeSerMontadoEDesmontadoInteiro() {
        for (var area : Assembly.AREAS) {
            var slots = area.project().slots();
            var installed = new LinkedHashSet<String>();
            boolean progress = true;
            while (progress) {
                progress = false;
                for (var slot : slots) {
                    if (!installed.contains(slot.id()) && Assembly.canInstall(area, installed, slot).ok()) {
                        installed.add(slot.id());
                        progress = true;
                    }
                }
            }
            assertEquals(slots.size(), installed.size(), "montar " + area.id());
            progress = true;
            while (progress) {
                progress = false;
                for (var slot : new ArrayList<>(slots)) {
                    if (installed.contains(slot.id()) && Assembly.canRemove(area, installed, slot).ok()) {
                        installed.remove(slot.id());
                        progress = true;
                    }
                }
            }
            assertTrue(installed.isEmpty(), "desmontar " + area.id());
        }
    }

    @Test
    void asAreasNaoSeSobrepoemECabemNaMesa() {
        var areas = Assembly.AREAS;
        for (int i = 0; i < areas.size(); i++) {
            for (var slot : areas.get(i).project().slots()) {
                var box = areas.get(i).place(slot.box());
                assertTrue(box.minX() >= 0 && box.maxX() <= 64 && box.minZ() >= 0 && box.maxZ() <= 48, areas.get(i).id() + " " + slot.id());
                for (int j = i + 1; j < areas.size(); j++) {
                    for (var other : areas.get(j).project().slots()) {
                        var otherBox = areas.get(j).place(other.box());
                        assertFalse(box.overlapsXZ(otherBox) && box.minY() < otherBox.maxY() && otherBox.minY() < box.maxY(),
                                areas.get(i).id() + " " + slot.id() + " x " + areas.get(j).id() + " " + other.id());
                    }
                }
            }
        }
    }

    @Test
    void semEstruturaSoAEstruturaEntra() {
        var check = Assembly.canInstall(HAND, Set.of(), HAND.project().slot("coil"));
        assertEquals(Assembly.Problem.NEEDS_HOUSING, check.problem());
        assertTrue(Assembly.canInstall(HAND, Set.of(), HAND.project().housing()).ok());
    }

    @Test
    void bobinaDaPalmaFicaEmbaixoDoAnel() {
        var check = Assembly.canInstall(HAND, installed("housing", "stabilizer"), HAND.project().slot("coil"));
        assertEquals(Assembly.Problem.COVERED, check.problem());
        assertEquals("stabilizer", check.other().id());
    }

    @Test
    void propulsorDaBotaEncaixaNaPontaDasPresilhas() {
        var boot = FOOT.project();
        assertTrue(Assembly.canInstall(FOOT, installed("housing"), boot.slot("coil")).ok());
        // Com o anel já na sola, a bobina não passa.
        var blocked = Assembly.canInstall(FOOT, installed("housing", "stabilizer"), boot.slot("coil"));
        assertEquals(Assembly.Problem.COVERED, blocked.problem());
        // As presilhas não saem enquanto seguram a bobina.
        var holds = Assembly.canRemove(FOOT, installed("housing", "coil"), boot.housing());
        assertEquals(Assembly.Problem.HOLDS_OTHERS, holds.problem());
        assertEquals("coil", holds.other().id());
    }

    @Test
    void placaDoAntebracoFechaAEletronica() {
        var check = Assembly.canInstall(HAND, installed("housing", "battery", "heat_sink", "fan", "forearm_plate"),
                HAND.project().slot("board"));
        assertEquals(Assembly.Problem.COVERED, check.problem());
        assertEquals("forearm_plate", check.other().id());
    }

    @Test
    void pecaVaiParaAAreaMaisPertoDoClique() {
        Map<String, Set<String>> installed = new HashMap<>();
        var right = Assembly.area("hand_right");
        var center = right.place(right.project().housing().box());
        var check = Assembly.place(installed, MOD + "hand_repulsor_housing", (center.minX() + center.maxX()) / 2, 16,
                (center.minZ() + center.maxZ()) / 2);
        assertTrue(check.ok());
        assertEquals("hand_right", check.area().id());
        assertEquals(Assembly.Problem.NOT_IN_PROJECT, Assembly.place(installed, MOD + "screws", 0, 0, 0).problem());
    }

    @Test
    void hologramaSoMostraPecasEmAreasComecadas() {
        Map<String, Set<String>> installed = new HashMap<>();
        assertEquals(2, Assembly.holograms(installed, MOD + "hand_repulsor_housing").size());
        assertTrue(Assembly.holograms(installed, MOD + "repulsor_coil").isEmpty());
        installed.put("foot_left", installed("housing"));
        var spots = Assembly.holograms(installed, MOD + "repulsor_coil");
        assertEquals(1, spots.size());
        assertEquals("foot_left", spots.get(0).area().id());
    }

    @Test
    void cliqueAchaAPecaMontada() {
        Map<String, Set<String>> installed = new HashMap<>();
        installed.put("hand_left", installed("housing", "battery"));
        var battery = HAND.place(HAND.project().slot("battery").box());
        var spot = Assembly.installedAt(installed, battery.minX() + 1, battery.maxY(), battery.minZ() + 1);
        assertNotNull(spot);
        assertEquals("battery", spot.slot().id());
    }

    @Test
    void ladoDireitoEspelhado() {
        var right = Assembly.area("hand_right");
        var thumbLeft = HAND.place(HAND.project().slot("clamp_left").box());
        var thumbRight = right.place(right.project().slot("clamp_left").box());
        // A presilha "de fora" fica no lado de fora do corpo nas duas mãos.
        assertTrue(thumbLeft.minZ() < HAND.z() + 2);
        assertTrue(thumbRight.maxZ() > right.z() + 8);
    }

    @Test
    void raioDeCimaAchaAPecaMaisAlta() {
        var hand = HAND.project();
        var installed = installed("housing", "coil", "stabilizer", "lens");
        var lens = HAND.place(hand.slot("lens").box());
        double x = (lens.minX() + lens.maxX()) / 2, z = (lens.minZ() + lens.maxZ()) / 2;
        // Olhando de cima, sobre a lente em pé na frente da palma, o primeiro que o raio encontra é ela.
        assertEquals("lens", Assembly.firstHit(HAND, installed, x, 40, z, 0, -1, 0).id());
        // Sobre a bobina (atrás da lente, encostada na palma), o raio chega nela.
        var coil = HAND.place(hand.slot("coil").box());
        assertEquals("coil", Assembly.firstHit(HAND, installed("housing", "coil"), (coil.minX() + coil.maxX()) / 2, 40, z, 0, -1, 0).id());
        // Um raio que passa ao lado não acerta nada.
        assertEquals(null, Assembly.firstHit(HAND, installed, x, 40, z, 1, 0, 0));
    }

    @Test
    void componentesCabemNaPlacaDeTodoMembro() {
        for (var area : Assembly.AREAS) {
            var board = area.place(area.project().slot(Assembly.BOARD_SLOT).box());
            for (var pad : Assembly.PADS) {
                // Os plugues ficam para fora da borda, na boca dos conectores.
                if (!pad.host().equals(Assembly.BOARD_SLOT) || pad.needs() != null) continue;
                var box = Assembly.onHost(area, pad.host(), pad.box());
                assertTrue(box.minX() >= board.minX() && box.maxX() <= board.maxX() && box.minZ() >= board.minZ()
                        && box.maxZ() <= board.maxZ() && box.minY() == board.maxY(), area.id() + " " + pad.id());
            }
        }
    }

    @Test
    void placaPrecisaEstarMontadaEDescoberta() {
        var chip = Assembly.pad("chip");
        assertEquals(Assembly.Problem.NEEDS_HOST, Assembly.canPlacePad(HAND, installed("housing"), Set.of(), chip).problem());
        assertTrue(Assembly.canPlacePad(HAND, installed("housing", "board"), Set.of(), chip).ok());
        assertEquals(Assembly.Problem.FULL, Assembly.canPlacePad(HAND, installed("housing", "board"), Set.of("chip"), chip).problem());
        var covered = Assembly.canPlacePad(HAND, installed("housing", "battery", "board", "heat_sink", "fan", "forearm_plate"), Set.of(), chip);
        assertEquals(Assembly.Problem.COVERED, covered.problem());
        assertEquals("forearm_plate", covered.other().id());
        assertEquals(Assembly.Problem.COVERED, Assembly.canRemovePad(FOOT,
                installed("housing", "battery", "board", "heat_sink", "fan", "shin_plate"), Set.of("chip"), chip).problem());
    }

    @Test
    void raioAchaIlhaLivreOuComponenteColocado() {
        var installed = installed("housing", "board");
        var chip = Assembly.onHost(HAND, Assembly.BOARD_SLOT, Assembly.pad("chip").box());
        double x = (chip.minX() + chip.maxX()) / 2, z = (chip.minZ() + chip.maxZ()) / 2;
        assertEquals("chip", Assembly.padHit(HAND, installed, Set.of(), MOD + "controller_chip", x, 40, z, 0, -1, 0).id());
        // Com um capacitor na mão, a ilha do chip não serve.
        assertEquals(null, Assembly.padHit(HAND, installed, Set.of(), MOD + "capacitor", x, 40, z, 0, -1, 0));
        // Sem nada na mão, só acha o que já está colocado.
        assertEquals(null, Assembly.padHit(HAND, installed, Set.of(), null, x, 40, z, 0, -1, 0));
        assertEquals("chip", Assembly.padHit(HAND, installed, Set.of("chip"), null, x, 40, z, 0, -1, 0).id());
        // Com a placa do antebraço por cima, a ilha fica escondida.
        var covered = installed("housing", "battery", "board", "heat_sink", "fan", "forearm_plate");
        assertEquals(null, Assembly.padHit(HAND, covered, Set.of(), MOD + "controller_chip", x, 40, z, 0, -1, 0));
    }

    @Test
    void conectorDaBateriaFicaNoVaoAteAPlaca() {
        var connector = Assembly.pad("battery_connector");
        for (var area : Assembly.AREAS) {
            var battery = area.place(area.project().slot(Assembly.BATTERY_SLOT).box());
            var board = area.place(area.project().slot(Assembly.BOARD_SLOT).box());
            var box = Assembly.onHost(area, connector.host(), connector.box());
            // Encostado na ponta da bateria, sem invadir a placa nem nenhuma outra peça do membro.
            assertTrue(box.minX() == battery.maxX() && box.maxX() <= board.minX(), area.id());
            for (var slot : area.project().slots()) {
                var other = area.place(slot.box());
                assertFalse(box.overlapsXZ(other) && box.minY() < other.maxY() && other.minY() < box.maxY(), area.id() + " " + slot.id());
            }
        }
    }

    @Test
    void conectorDaBateriaPrecisaDaBateriaEDoMembroAberto() {
        var connector = Assembly.pad("battery_connector");
        assertEquals(Assembly.Problem.NEEDS_HOST, Assembly.canPlacePad(HAND, installed("housing"), Set.of(), connector).problem());
        // O dissipador e a ventoinha ficam em cima da bateria, mas não tampam a ponta dela.
        assertTrue(Assembly.canPlacePad(HAND, installed("housing", "battery", "heat_sink", "fan"), Set.of(), connector).ok());
        var covered = Assembly.canPlacePad(FOOT, installed("housing", "battery", "board", "heat_sink", "fan", "shin_plate"), Set.of(), connector);
        assertEquals(Assembly.Problem.COVERED, covered.problem());
        assertEquals("shin_plate", covered.other().id());
        // A bateria não sai com o conector, e o conector da bateria não ocupa os da placa.
        var battery = HAND.project().slot(Assembly.BATTERY_SLOT);
        assertTrue(Assembly.hasPads(battery, Set.of("battery_connector")));
        assertFalse(Assembly.hasPads(battery, Set.of("connector_1")));
        assertFalse(Assembly.hasPads(HAND.project().slot(Assembly.BOARD_SLOT), Set.of("battery_connector")));
        // Com o conector na mão e só a bateria livre, não há aviso: é só mirar na ponta dela.
        assertTrue(Assembly.accessFor(HAND, installed("housing", "battery"), MOD + "connector").ok());
        assertEquals(Assembly.Problem.NEEDS_HOST, Assembly.accessFor(HAND, installed("housing"), MOD + "connector").problem());
    }

    @Test
    void raioDeCimaAchaOConectorDaBateria() {
        var box = Assembly.onHost(HAND, Assembly.BATTERY_SLOT, Assembly.pad("battery_connector").box());
        double x = (box.minX() + box.maxX()) / 2, z = (box.minZ() + box.maxZ()) / 2;
        var installed = installed("housing", "battery", "board", "heat_sink", "fan");
        assertEquals("battery_connector", Assembly.padHit(HAND, installed, Set.of(), MOD + "connector", x, 40, z, 0, -1, 0).id());
        assertEquals(null, Assembly.padHit(HAND, installed, Set.of(), MOD + "connector", x, 40, z + 20, 0, -1, 0));
    }

    @Test
    void girarQuatroVezesVoltaAoComeco() {
        var box = new Assembly.Box(1, 2, 3, 5, 6, 9);
        assertEquals(box, box.rotate(4));
        var north = new Assembly.Box(6, 0, 0, 10, 1, 2);
        assertEquals(new Assembly.Box(14, 0, 6, 16, 1, 10), north.rotate(1));
        var point = Assembly.rotate(3, 5, 1);
        assertEquals(11, point[0]);
        assertEquals(3, point[1]);
    }
}
