package br.tonydeferro;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** O raio do repulsor no mundo: fere e empurra o que está na frente (na mesa de testes e na mão do jogador). */
final class Beam {
    private Beam() {}

    /**
     * Um tick do raio saindo de `origin` na direção `dir` (normalizada): empurra quem está no feixe e, a cada meio
     * segundo, fere os seres vivos. `shooter` (quem atira) e os membros soltos não são atingidos.
     */
    static void strike(ServerLevel level, Vec3 origin, Vec3 dir, Firing.Shot shot, long time, Entity shooter) {
        var end = origin.add(dir.scale(shot.reach()));
        var box = new AABB(origin, end).inflate(Firing.BEAM_RADIUS + 1);
        for (var entity : level.getEntities(shooter, box, e -> !(e instanceof LooseLimb))) {
            var center = entity.getBoundingBox().getCenter();
            double along = center.subtract(origin).dot(dir);
            if (along < 0 || along > shot.reach()) continue;
            double off = center.subtract(origin.add(dir.scale(along))).length();
            if (off > Firing.BEAM_RADIUS + entity.getBbWidth() / 2) continue;
            var kick = dir.scale(.12 * shot.level());
            entity.push(kick.x, kick.y, kick.z);
            entity.hurtMarked = true;
            if (entity instanceof LivingEntity living && time % 10 == 0) {
                living.hurt(shooter == null ? level.damageSources().magic() : level.damageSources().indirectMagic(shooter, shooter),
                        (float) shot.damage());
            } else if (entity instanceof ItemEntity) {
                entity.push(kick.x * 2, kick.y * 2, kick.z * 2);
            }
        }
    }
}
