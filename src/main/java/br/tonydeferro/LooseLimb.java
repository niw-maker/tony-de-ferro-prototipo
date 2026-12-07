package br.tonydeferro;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkHooks;

/**
 * Um membro que soltou da mesa no teste: o coice venceu as presilhas. Ele voa no sentido contrário ao raio enquanto a
 * bobina ainda empurra, cai rodopiando e, ao bater, estoura (sem quebrar blocos) e espalha as peças no chão.
 */
final class LooseLimb extends Entity {
    /** O projeto (manopla ou bota) e as peças montadas, separadas por vírgula: é o que o desenho mostra. */
    private static final EntityDataAccessor<String> PROJECT = SynchedEntityData.defineId(LooseLimb.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<String> PARTS = SynchedEntityData.defineId(LooseLimb.class, EntityDataSerializers.STRING);
    /** Ticks que a bobina ainda empurra depois de soltar. */
    private static final int THRUST_TICKS = 30;

    private final List<ItemStack> drops = new ArrayList<>();
    private Vec3 push = Vec3.ZERO;
    private int thrust;
    /** Giro do rodopio (graus por tick), só para o desenho. */
    float spinX, spinZ, spinXOld, spinZOld;

    LooseLimb(EntityType<? extends LooseLimb> type, Level level) {
        super(type, level);
    }

    /** Um membro solto agora, saindo de `pos` com o impulso dado e empurrado na direção `push` (por tick). */
    static LooseLimb launch(Level level, Vec3 pos, Assembly.Project project, List<String> parts, List<ItemStack> drops,
                            Vec3 velocity, Vec3 push) {
        var limb = new LooseLimb(WorkshopEntities.LOOSE_LIMB.get(), level);
        limb.setPos(pos);
        limb.entityData.set(PROJECT, project.id());
        limb.entityData.set(PARTS, String.join(",", parts));
        limb.drops.addAll(drops);
        limb.setDeltaMovement(velocity);
        limb.push = push;
        limb.thrust = THRUST_TICKS;
        return limb;
    }

    Assembly.Project project() {
        return entityData.get(PROJECT).equals(Assembly.BOOT.id()) ? Assembly.BOOT : Assembly.GAUNTLET;
    }

    List<String> parts() {
        return List.of(entityData.get(PARTS).split(","));
    }

    /** A bobina ainda está empurrando (o desenho mostra o brilho na lente). */
    boolean thrusting() {
        return thrust > 0 || tickCount < THRUST_TICKS;
    }

    @Override
    protected void defineSynchedData() {
        entityData.define(PROJECT, Assembly.BOOT.id());
        entityData.define(PARTS, "");
    }

    @Override
    public void tick() {
        super.tick();
        spinXOld = spinX;
        spinZOld = spinZ;
        spinX += 23;
        spinZ += 11;
        var motion = getDeltaMovement().add(0, -.05, 0);
        if (thrust > 0) {
            thrust--;
            motion = motion.add(push);
        }
        setDeltaMovement(motion.scale(.97));
        move(MoverType.SELF, getDeltaMovement());
        if (level().isClientSide) {
            if (thrusting()) level().addParticle(ParticleTypes.SMOKE, getX(), getY(), getZ(), 0, .02, 0);
            return;
        }
        if (tickCount > 4 && (horizontalCollision || verticalCollision) || tickCount > 200) crash();
    }

    /** Bateu: estoura sem quebrar blocos e espalha as peças. */
    private void crash() {
        var level = (ServerLevel) level();
        level.explode(this, getX(), getY(), getZ(), .6f, Level.ExplosionInteraction.NONE);
        level.playSound(null, getX(), getY(), getZ(), SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, .8f, 1.4f);
        for (var stack : drops) spawnAtLocation(stack, .2f);
        discard();
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        entityData.set(PROJECT, tag.getString("project"));
        entityData.set(PARTS, tag.getString("parts"));
        drops.clear();
        for (var item : tag.getList("drops", Tag.TAG_COMPOUND)) drops.add(ItemStack.of((CompoundTag) item));
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putString("project", entityData.get(PROJECT));
        tag.putString("parts", entityData.get(PARTS));
        var list = new ListTag();
        for (var stack : drops) list.add(stack.save(new CompoundTag()));
        tag.put("drops", list);
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }
}
