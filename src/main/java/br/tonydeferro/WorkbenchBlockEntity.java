package br.tonydeferro;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.registries.ForgeRegistries;

/** O que está montado em cada área da mesa (fica só no bloco principal, o canto da cabeça). */
final class WorkbenchBlockEntity extends BlockEntity {
    /** Área → peças montadas, na ordem em que entraram. */
    private final Map<String, Set<String>> installed = new LinkedHashMap<>();
    /** Área → componentes já encaixados na placa de controle dela. */
    private final Map<String, Set<String>> pads = new LinkedHashMap<>();
    /** Área → perninha soldada (id do {@link Assembly.PinRef}) → como ficou a solda. */
    private final Map<String, Map<String, Solder>> joints = new LinkedHashMap<>();

    /** Área → fio (id de {@link Wiring.Wire#id}) → como ele está. */
    private final Map<String, Map<String, Wiring.Wire>> wires = new LinkedHashMap<>();

    /** Área → peças queimadas (ids de {@link Overload}): param de funcionar até serem trocadas. */
    private final Map<String, Set<String>> broken = new LinkedHashMap<>();
    /** O calor das peças de cada área (só no servidor; não é salvo: esfria sozinho). */
    private final Map<String, Overload> overloads = new HashMap<>();

    /** Área → carga da bateria dela (0 a 1; sem entrada = cheia). */
    private final Map<String, Double> charge = new LinkedHashMap<>();
    /** O painel de testes: qual membro comanda, a potência e se está disparando. */
    private Firing.Control control = Firing.Control.OFF;
    /** Quanto as presilhas de cada área já cederam (só no servidor; 1 = soltou) e quem estava disparando no tick anterior. */
    private final Map<String, Double> strain = new HashMap<>();
    private final Set<String> firing = new java.util.HashSet<>();
    /** A carga mudou desde a última vez que foi mandada para os jogadores. */
    private boolean chargeDirty;

    /** A fonte de bancada desta mesa: garras, tensão, limite de corrente e se está ligada. */
    private Circuit.Supply supply = Circuit.Supply.OFF;

    /** Uma solda salva: o resultado e quanto estanho ficou. */
    record Solder(Soldering.Quality quality, float amount) {}

    WorkbenchBlockEntity(BlockPos pos, BlockState state) {
        super(WorkshopBlocks.WORKBENCH_ENTITY.get(), pos, state);
    }

    Map<String, Set<String>> installed() {
        return Collections.unmodifiableMap(installed);
    }

    boolean has(Assembly.Area area, Assembly.Slot slot) {
        var ids = installed.get(area.id());
        return ids != null && ids.contains(slot.id());
    }

    Set<String> pads(Assembly.Area area) {
        return Collections.unmodifiableSet(pads.getOrDefault(area.id(), Set.of()));
    }

    Map<String, Solder> joints(Assembly.Area area) {
        return Collections.unmodifiableMap(joints.getOrDefault(area.id(), Map.of()));
    }

    /** Grava (ou apaga, com NONE) a solda de uma perninha. */
    void setJoint(Assembly.Area area, Assembly.PinRef ref, Soldering.Quality quality, float amount) {
        if (quality == Soldering.Quality.NONE) {
            var map = joints.get(area.id());
            if (map != null && map.remove(ref.id()) != null && map.isEmpty()) joints.remove(area.id());
        } else {
            joints.computeIfAbsent(area.id(), id -> new LinkedHashMap<>()).put(ref.id(), new Solder(quality, amount));
        }
        changed();
    }

    Collection<Wiring.Wire> wires(Assembly.Area area) {
        var map = wires.get(area.id());
        return map == null ? List.of() : Collections.unmodifiableCollection(map.values());
    }

    Wiring.Wire wire(Assembly.Area area, String id) {
        var map = wires.get(area.id());
        return map == null ? null : map.get(id);
    }

    /** Os copinhos deste membro que têm a ponta de um fio. */
    Set<String> wiredPins(Assembly.Area area) {
        var pins = new LinkedHashSet<String>();
        for (var wire : wires(area)) {
            pins.add(wire.a());
            pins.add(wire.b());
        }
        return pins;
    }

    /** Grava um fio (novo ou mudado); com `wire` null, tira o fio `id`. */
    void setWire(Assembly.Area area, String id, Wiring.Wire wire) {
        if (wire == null) {
            repair(area, "wire:" + id);
            var map = wires.get(area.id());
            if (map != null && map.remove(id) != null && map.isEmpty()) wires.remove(area.id());
        } else {
            wires.computeIfAbsent(area.id(), key -> new LinkedHashMap<>()).put(wire.id(), wire);
        }
        changed();
    }

    Circuit.Supply supply() {
        return supply;
    }

    void setSupply(Circuit.Supply supply) {
        this.supply = supply;
        changed();
    }

    /** O que o circuito de um membro precisa: peças, componentes, soldas e fios. */
    Circuit.Limb limb(Assembly.Area area) {
        var qualities = new LinkedHashMap<String, Soldering.Quality>();
        joints(area).forEach((pin, solder) -> qualities.put(pin, solder.quality()));
        return new Circuit.Limb(installed.getOrDefault(area.id(), Set.of()), pads(area), qualities, wires(area), broken(area),
                charge(area), control.command(area.id(), Circuit.controlLinked(pads(area), qualities,
                        level == null ? 0 : level.getGameTime())));
    }

    double charge(Assembly.Area area) {
        return charge.getOrDefault(area.id(), 1.0);
    }

    Firing.Control control() {
        return control;
    }

    void setControl(Firing.Control control) {
        this.control = control;
        changed();
    }

    Set<String> broken(Assembly.Area area) {
        return Collections.unmodifiableSet(broken.getOrDefault(area.id(), Set.of()));
    }

    /** Tira a marca de queimada (a peça saiu da mesa). */
    private void repair(Assembly.Area area, String part) {
        var set = broken.get(area.id());
        if (set != null && set.remove(part) && set.isEmpty()) broken.remove(area.id());
    }

    /**
     * Um tick no servidor: resolve o circuito dos membros com alguma fonte ligada (bateria no chicote ou garras da
     * fonte), esquenta o que passou do limite e queima o que chegou ao fim, com estalo e fumaça.
     */
    void serverTick() {
        if (!(level instanceof ServerLevel server)) return;
        long time = server.getGameTime();
        for (var area : Assembly.AREAS) {
            var limb = limb(area);
            boolean battery = limb.installed().contains(Assembly.BATTERY_SLOT) && limb.pads().contains("plug_battery");
            boolean powered = battery || supply.on() && supply.clipped(area.id());
            var overload = overloads.get(area.id());
            if (!powered && overload == null) {
                firing.remove(area.id());
                continue;
            }
            if (overload == null) overloads.put(area.id(), overload = new Overload());
            var result = Circuit.solve(limb, supply, area.id(), time);
            var burnt = overload.tick(limb, result);
            for (var part : burnt) burn(server, area, limb, part);
            if (battery && !limb.broken(Assembly.BATTERY_SLOT)) {
                double before = charge(area), after = Firing.drain(before, result.batteryAmps());
                if (after != before) {
                    charge.put(area.id(), after);
                    chargeDirty = true;
                }
            }
            fire(server, area, limb, Firing.shot(Circuit.coil(limb, result.coilVolts())), time);
            if (!powered && overload.cold()) overloads.remove(area.id());
        }
        // A carga muda devagar: manda para os jogadores uma vez por segundo.
        if (chargeDirty && time % 20 == 0) {
            chargeDirty = false;
            changed();
        }
    }

    /**
     * O disparo de um membro neste tick: o raio fere e empurra quem está na frente, zumbe, e o coice força as
     * presilhas; se elas cedem de vez, o membro solta e voa.
     */
    private void fire(ServerLevel server, Assembly.Area area, Circuit.Limb limb, Firing.Shot shot, long time) {
        if (shot == null || !limb.installed().contains("lens")) {
            firing.remove(area.id());
            strain.computeIfPresent(area.id(), (k, s) -> s > .02 ? s - .02 : null);
            return;
        }
        var beam = Firing.beam(area);
        var origin = world(beam[0]);
        var tip = world(new double[] {beam[0][0] + beam[1][0], beam[0][1] + beam[1][1], beam[0][2] + beam[1][2]});
        var dir = tip.subtract(origin).normalize();
        if (firing.add(area.id())) server.playSound(null, origin.x, origin.y, origin.z, SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 1, 1.6f);
        if (time % 20 == 0) server.playSound(null, origin.x, origin.y, origin.z, SoundEvents.BEACON_AMBIENT, SoundSource.BLOCKS, 1.2f, 1.8f);
        Beam.strike(server, origin, dir, shot, time, null);
        if (Firing.intoTable(area)) return;
        double before = strain.getOrDefault(area.id(), 0.0);
        double after = Firing.strain(before, shot.level(), Firing.hold(limb.installed()));
        if (after >= 1) {
            breakFree(server, area, limb, dir, shot);
            return;
        }
        if (after > 0) {
            strain.put(area.id(), after);
            if (time % 8 == 0) {
                var at = world(Assembly.center(area));
                server.playSound(null, at.x, at.y, at.z, SoundEvents.CHAIN_HIT, SoundSource.BLOCKS, .6f + (float) after * .4f, .5f);
            }
        } else {
            strain.remove(area.id());
        }
    }

    /** As presilhas cederam: o membro sai da mesa e voa no sentido contrário ao raio, levando as peças junto. */
    private void breakFree(ServerLevel server, Assembly.Area area, Circuit.Limb limb, Vec3 dir, Firing.Shot shot) {
        var parts = new ArrayList<>(limb.installed());
        var drops = new ArrayList<ItemStack>();
        for (var slot : area.project().slots()) {
            if (has(area, slot) && !limb.broken(slot.id())) drops.add(stack(slot.item()));
        }
        for (var pad : Assembly.PADS) {
            if (!pad.builtIn() && pads(area).contains(pad.id()) && !limb.broken(pad.id())) drops.add(stack(pad.item()));
        }
        for (var wire : wires(area)) if (!limb.broken(Overload.wire(wire))) drops.add(stack(TonyDeFerro.ID + ":copper_wire"));
        clearArea(area);
        var at = world(Assembly.center(area)).add(0, .3, 0);
        var velocity = dir.scale(-(.5 + .3 * shot.level())).add(0, .35, 0);
        server.addFreshEntity(LooseLimb.launch(server, at, area.project(), parts, drops, velocity, dir.scale(-.06 * shot.level())));
        server.playSound(null, at.x, at.y, at.z, SoundEvents.ITEM_BREAK, SoundSource.BLOCKS, 1, .6f);
        server.playSound(null, at.x, at.y, at.z, SoundEvents.FIRECHARGE_USE, SoundSource.BLOCKS, 1, 1.2f);
    }

    /** Esvazia uma área: peças, componentes, soldas, fios, queimados, carga; solta as garras e o cabo do painel dela. */
    private void clearArea(Assembly.Area area) {
        installed.remove(area.id());
        pads.remove(area.id());
        joints.remove(area.id());
        wires.remove(area.id());
        broken.remove(area.id());
        charge.remove(area.id());
        strain.remove(area.id());
        overloads.remove(area.id());
        firing.remove(area.id());
        if (area.id().equals(supply.area())) supply = new Circuit.Supply(null, null, null, supply.volts(), supply.amps(), supply.on());
        if (area.id().equals(control.area())) control = control.unplug();
        changed();
    }

    /**
     * Tira o membro inteiro da mesa (o repulsor pronto vira item): tudo o que está nele vai junto, do jeito que está.
     * A área fica vazia.
     */
    CompoundTag pack(Assembly.Area area) {
        var tag = new CompoundTag();
        tag.putString("area", area.id());
        tag.put("installed", strings(installed.get(area.id())));
        tag.put("pads", strings(pads.get(area.id())));
        var solders = new CompoundTag();
        joints(area).forEach((pin, solder) -> {
            var one = new CompoundTag();
            one.putString("q", solder.quality().name());
            one.putFloat("a", solder.amount());
            solders.put(pin, one);
        });
        tag.put("joints", solders);
        var list = new ListTag();
        for (var wire : wires(area)) list.add(saveWire(wire));
        tag.put("wires", list);
        tag.put("broken", strings(broken.get(area.id())));
        tag.putDouble("charge", charge(area));
        clearArea(area);
        return tag;
    }

    /** Põe de volta na mesa um membro que saiu como item (a área precisa estar vazia). */
    void unpack(Assembly.Area area, CompoundTag tag) {
        clearArea(area);
        var limb = limbOf(tag, Circuit.STANDBY);
        var slots = new LinkedHashSet<String>();
        for (var id : limb.installed()) if (area.project().slot(id) != null) slots.add(id);
        if (!slots.isEmpty()) installed.put(area.id(), slots);
        if (!limb.pads().isEmpty()) pads.put(area.id(), new LinkedHashSet<>(limb.pads()));
        var map = new LinkedHashMap<String, Solder>();
        var solders = tag.getCompound("joints");
        for (var pin : solders.getAllKeys()) {
            try {
                map.put(pin, new Solder(Soldering.Quality.valueOf(solders.getCompound(pin).getString("q")), solders.getCompound(pin).getFloat("a")));
            } catch (IllegalArgumentException ignored) {
                // Resultado desconhecido: a perninha fica sem solda.
            }
        }
        if (!map.isEmpty()) joints.put(area.id(), map);
        var cables = new LinkedHashMap<String, Wiring.Wire>();
        for (var wire : limb.wires()) cables.put(wire.id(), wire);
        if (!cables.isEmpty()) wires.put(area.id(), cables);
        if (!limb.broken().isEmpty()) broken.put(area.id(), new LinkedHashSet<>(limb.broken()));
        if (tag.contains("charge")) charge.put(area.id(), Circuit.clamp(tag.getDouble("charge"), 0, 1));
        changed();
    }

    /** O circuito de um membro guardado num item (o repulsor pronto), com a fração que a placa manda para a bobina. */
    static Circuit.Limb limbOf(CompoundTag tag, double command) {
        var installed = new LinkedHashSet<String>();
        for (var id : tag.getList("installed", Tag.TAG_STRING)) installed.add(id.getAsString());
        var padIds = new LinkedHashSet<String>();
        for (var id : tag.getList("pads", Tag.TAG_STRING)) if (Assembly.pad(id.getAsString()) != null) padIds.add(id.getAsString());
        var qualities = new LinkedHashMap<String, Soldering.Quality>();
        var solders = tag.getCompound("joints");
        for (var pin : solders.getAllKeys()) {
            if (Assembly.pinRef(pin) == null) continue;
            try {
                qualities.put(pin, Soldering.Quality.valueOf(solders.getCompound(pin).getString("q")));
            } catch (IllegalArgumentException ignored) {
                // Fica sem solda.
            }
        }
        var cables = new ArrayList<Wiring.Wire>();
        for (var item : tag.getList("wires", Tag.TAG_COMPOUND)) {
            var wire = loadWire((CompoundTag) item);
            if (wire != null) cables.add(wire);
        }
        var burnt = new LinkedHashSet<String>();
        for (var id : tag.getList("broken", Tag.TAG_STRING)) burnt.add(id.getAsString());
        double full = tag.contains("charge") ? tag.getDouble("charge") : 1;
        return new Circuit.Limb(installed, padIds, qualities, cables, burnt, full, command);
    }

    private static ListTag strings(java.util.Collection<String> values) {
        var list = new ListTag();
        if (values != null) values.forEach(value -> list.add(StringTag.valueOf(value)));
        return list;
    }

    static CompoundTag saveWire(Wiring.Wire wire) {
        var one = new CompoundTag();
        one.putString("a", wire.a());
        one.putString("b", wire.b());
        one.putBoolean("red", wire.red());
        one.putBoolean("cut", wire.cut());
        one.putFloat("slack", wire.slack());
        one.put("ea", save(wire.endA()));
        one.put("eb", save(wire.endB()));
        return one;
    }

    static Wiring.Wire loadWire(CompoundTag one) {
        var a = one.getString("a");
        var b = one.getString("b");
        if (Assembly.pinRef(a) == null || Assembly.pinRef(b) == null) return null;
        return new Wiring.Wire(a, b, one.getBoolean("red"), one.getBoolean("cut"), one.getFloat("slack"),
                loadEnd(one.getCompound("ea")), loadEnd(one.getCompound("eb")));
    }

    /** Um ponto da mesa (pixels) no mundo, girado com ela. */
    private Vec3 world(double[] p) {
        var flat = Assembly.rotate(p[0], p[2], WorkbenchBlock.turns(getBlockState().getValue(WorkbenchBlock.FACING)));
        return new Vec3(worldPosition.getX() + flat[0] / 16, worldPosition.getY() + p[1] / 16, worldPosition.getZ() + flat[1] / 16);
    }

    private void burn(ServerLevel server, Assembly.Area area, Circuit.Limb limb, String part) {
        broken.computeIfAbsent(area.id(), id -> new LinkedHashSet<>()).add(part);
        changed();
        var p = Overload.where(area, limb, part);
        if (p == null) return;
        var flat = Assembly.rotate(p[0], p[2], WorkbenchBlock.turns(getBlockState().getValue(WorkbenchBlock.FACING)));
        double x = worldPosition.getX() + flat[0] / 16, y = worldPosition.getY() + p[1] / 16, z = worldPosition.getZ() + flat[1] / 16;
        boolean pop = !part.equals("coil") && !part.startsWith("wire:");
        server.playSound(null, x, y, z, pop ? SoundEvents.FIREWORK_ROCKET_BLAST : SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS,
                pop ? .7f : .6f, pop ? 1.7f : .8f);
        // As faíscas e a fumaça são desenhadas por cada jogo, na escala das peças (as do Minecraft são do tamanho de blocos).
    }

    void installPad(Assembly.Area area, Assembly.Pad pad) {
        pads.computeIfAbsent(area.id(), id -> new LinkedHashSet<>()).add(pad.id());
        changed();
    }

    void removePad(Assembly.Area area, Assembly.Pad pad) {
        repair(area, pad.id());
        // Sem o conector de controle, o cabo do painel fica solto.
        if (pad.id().equals("connector_3") && area.id().equals(control.area())) control = control.unplug();
        var ids = pads.get(area.id());
        if (ids != null && ids.remove(pad.id()) && ids.isEmpty()) pads.remove(area.id());
        changed();
    }

    void install(Assembly.Area area, Assembly.Slot slot) {
        // Bateria nova chega carregada.
        if (slot.id().equals(Assembly.BATTERY_SLOT)) charge.remove(area.id());
        installed.computeIfAbsent(area.id(), id -> new LinkedHashSet<>()).add(slot.id());
        changed();
    }

    void remove(Assembly.Area area, Assembly.Slot slot) {
        repair(area, slot.id());
        var ids = installed.get(area.id());
        if (ids != null && ids.remove(slot.id()) && ids.isEmpty()) installed.remove(area.id());
        changed();
    }

    /** Itens das peças montadas, para devolver quando a mesa quebra. */
    List<ItemStack> contents() {
        var stacks = new ArrayList<ItemStack>();
        for (var area : Assembly.AREAS) {
            for (var slot : area.project().slots()) {
                if (has(area, slot)) stacks.add(stack(slot.item()));
            }
            for (var pad : Assembly.PADS) {
                if (!pad.builtIn() && pads(area).contains(pad.id())) stacks.add(stack(pad.item()));
            }
            // Os fios voltam como fio de cobre; o tubo termo-retrátil se perde.
            for (int i = 0; i < wires(area).size(); i++) stacks.add(stack(TonyDeFerro.ID + ":copper_wire"));
        }
        return stacks;
    }

    static ItemStack stack(Assembly.Slot slot) {
        return stack(slot.item());
    }

    static ItemStack stack(String id) {
        var item = ForgeRegistries.ITEMS.getValue(new ResourceLocation(id));
        return item == null ? ItemStack.EMPTY : new ItemStack(item);
    }

    private void changed() {
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_ALL);
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        var areas = new CompoundTag();
        installed.forEach((area, ids) -> {
            var list = new ListTag();
            ids.forEach(id -> list.add(StringTag.valueOf(id)));
            areas.put(area, list);
        });
        tag.put("areas", areas);
        var boards = new CompoundTag();
        pads.forEach((area, ids) -> {
            var list = new ListTag();
            ids.forEach(id -> list.add(StringTag.valueOf(id)));
            boards.put(area, list);
        });
        tag.put("pads", boards);
        var solders = new CompoundTag();
        joints.forEach((area, map) -> {
            var areaTag = new CompoundTag();
            map.forEach((id, solder) -> {
                var one = new CompoundTag();
                one.putString("q", solder.quality().name());
                one.putFloat("a", solder.amount());
                areaTag.put(id, one);
            });
            solders.put(area, areaTag);
        });
        tag.put("joints", solders);
        var cables = new CompoundTag();
        wires.forEach((area, map) -> {
            var list = new ListTag();
            map.values().forEach(wire -> {
                var one = new CompoundTag();
                one.putString("a", wire.a());
                one.putString("b", wire.b());
                one.putBoolean("red", wire.red());
                one.putBoolean("cut", wire.cut());
                one.putFloat("slack", wire.slack());
                one.put("ea", save(wire.endA()));
                one.put("eb", save(wire.endB()));
                list.add(one);
            });
            cables.put(area, list);
        });
        tag.put("wires", cables);
        var power = new CompoundTag();
        if (supply.area() != null) power.putString("area", supply.area());
        if (supply.red() != null) power.putString("red", supply.red());
        if (supply.black() != null) power.putString("black", supply.black());
        power.putFloat("volts", (float) supply.volts());
        power.putFloat("amps", (float) supply.amps());
        power.putBoolean("on", supply.on());
        tag.put("supply", power);
        var burnt = new CompoundTag();
        broken.forEach((area, parts) -> {
            var list = new ListTag();
            parts.forEach(part -> list.add(StringTag.valueOf(part)));
            burnt.put(area, list);
        });
        tag.put("broken", burnt);
        var charges = new CompoundTag();
        charge.forEach(charges::putDouble);
        tag.put("charge", charges);
        var panel = new CompoundTag();
        if (control.area() != null) panel.putString("area", control.area());
        panel.putDouble("throttle", control.throttle());
        panel.putBoolean("firing", control.firing());
        tag.put("control", panel);
    }

    private static CompoundTag save(Wiring.End end) {
        var tag = new CompoundTag();
        tag.putFloat("strip", end.strip());
        tag.putString("tube", end.tube().name());
        tag.putFloat("shrink", end.shrink());
        tag.putFloat("burn", end.burn());
        return tag;
    }

    private static Wiring.End loadEnd(CompoundTag tag) {
        Wiring.Tube tube;
        try {
            tube = Wiring.Tube.valueOf(tag.getString("tube"));
        } catch (IllegalArgumentException e) {
            tube = Wiring.Tube.NONE;
        }
        return new Wiring.End(tag.getFloat("strip"), tube, tag.getFloat("shrink"), tag.getFloat("burn"));
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        installed.clear();
        var areas = tag.getCompound("areas");
        for (var area : Assembly.AREAS) {
            var ids = new LinkedHashSet<String>();
            for (var id : areas.getList(area.id(), Tag.TAG_STRING)) {
                if (area.project().slot(id.getAsString()) != null) ids.add(id.getAsString());
            }
            if (!ids.isEmpty()) installed.put(area.id(), ids);
        }
        pads.clear();
        var boards = tag.getCompound("pads");
        for (var area : Assembly.AREAS) {
            var ids = new LinkedHashSet<String>();
            for (var id : boards.getList(area.id(), Tag.TAG_STRING)) {
                if (Assembly.pad(id.getAsString()) != null) ids.add(id.getAsString());
            }
            if (!ids.isEmpty()) pads.put(area.id(), ids);
        }
        joints.clear();
        var solders = tag.getCompound("joints");
        for (var area : Assembly.AREAS) {
            var areaTag = solders.getCompound(area.id());
            var map = new LinkedHashMap<String, Solder>();
            for (var id : areaTag.getAllKeys()) {
                var one = areaTag.getCompound(id);
                if (Assembly.pinRef(id) == null) continue;
                try {
                    map.put(id, new Solder(Soldering.Quality.valueOf(one.getString("q")), one.getFloat("a")));
                } catch (IllegalArgumentException ignored) {
                    // Resultado desconhecido (versão antiga): a perninha fica sem solda.
                }
            }
            if (!map.isEmpty()) joints.put(area.id(), map);
        }
        wires.clear();
        var cables = tag.getCompound("wires");
        for (var area : Assembly.AREAS) {
            var map = new LinkedHashMap<String, Wiring.Wire>();
            for (var item : cables.getList(area.id(), Tag.TAG_COMPOUND)) {
                var one = (CompoundTag) item;
                var a = one.getString("a");
                var b = one.getString("b");
                if (Assembly.pinRef(a) == null || Assembly.pinRef(b) == null) continue;
                var wire = new Wiring.Wire(a, b, one.getBoolean("red"), one.getBoolean("cut"), one.getFloat("slack"),
                        loadEnd(one.getCompound("ea")), loadEnd(one.getCompound("eb")));
                map.put(wire.id(), wire);
            }
            if (!map.isEmpty()) wires.put(area.id(), map);
        }
        broken.clear();
        var burnt = tag.getCompound("broken");
        for (var area : Assembly.AREAS) {
            var parts = new LinkedHashSet<String>();
            for (var part : burnt.getList(area.id(), Tag.TAG_STRING)) parts.add(part.getAsString());
            if (!parts.isEmpty()) broken.put(area.id(), parts);
        }
        charge.clear();
        var charges = tag.getCompound("charge");
        for (var area : Assembly.AREAS) if (charges.contains(area.id())) charge.put(area.id(), Circuit.clamp(charges.getDouble(area.id()), 0, 1));
        control = Firing.Control.OFF;
        if (tag.contains("control")) {
            var panel = tag.getCompound("control");
            var area = panel.contains("area") && Assembly.area(panel.getString("area")) != null ? panel.getString("area") : null;
            control = new Firing.Control(area, Circuit.clamp(panel.getDouble("throttle"), 0, Firing.MAX_THROTTLE),
                    area != null && panel.getBoolean("firing"));
        }
        supply = Circuit.Supply.OFF;
        if (tag.contains("supply")) {
            var power = tag.getCompound("supply");
            String area = power.contains("area") && Assembly.area(power.getString("area")) != null ? power.getString("area") : null;
            String red = area != null && Assembly.pinRef(power.getString("red")) != null ? power.getString("red") : null;
            String black = area != null && Assembly.pinRef(power.getString("black")) != null ? power.getString("black") : null;
            supply = new Circuit.Supply(area, red, black, 0, 0, power.getBoolean("on")).set(power.getFloat("volts"), power.getFloat("amps"));
        }
    }

    @Override
    public CompoundTag getUpdateTag() {
        return saveWithoutMetadata();
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public AABB getRenderBoundingBox() {
        // A mesa ocupa até 4 blocos em qualquer direção a partir deste canto, e as peças sobem acima do tampo.
        // O raio do teste vai bem mais longe: até uns 12 blocos para cima (manopla) ou ao longo da mesa (bota).
        return new AABB(worldPosition).inflate(16, 0, 16).expandTowards(0, 16, 0);
    }
}
