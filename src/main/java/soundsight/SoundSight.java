package soundsight;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;

public class SoundSight implements ClientModInitializer {
    private static final long LIFETIME_MS = 4000; // how long a highlight stays

    private record Mark(Entity entity, BlockPos pos, int color, long expires) {}
    private final Map<Object, Mark> marks = new HashMap<>();
    private Object lastLevel;

    @Override
    public void onInitializeClient() {
        ClientLifecycleEvents.CLIENT_STARTED.register(client ->
            client.getSoundManager().addListener((sound, events, range) -> onSound(sound)));
        LevelRenderEvents.BEFORE_GIZMOS.register(context -> draw());
    }

    private void onSound(SoundInstance sound) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || sound.isRelative()) return;
        SoundSource source = sound.getSource();
        if (source == SoundSource.MUSIC || source == SoundSource.WEATHER
                || source == SoundSource.AMBIENT || source == SoundSource.UI) return;

        Vec3 at = new Vec3(sound.getX(), sound.getY(), sound.getZ());

        // Find the entity closest to where the sound came from
        Entity nearest = null;
        double best = 1.5 * 1.5;
        for (Entity e : mc.level.entitiesForRendering()) {
            double d = e.getBoundingBox().distanceToSqr(at);
            if (d < best) { best = d; nearest = e; }
        }
        if (nearest == mc.player) return; // ignore your own noises
        if (source == SoundSource.BLOCKS || source == SoundSource.RECORDS) nearest = null;

        BlockPos pos = BlockPos.containing(at);
        int color = switch (source) {
            case HOSTILE -> 0xFFFF3030;  // red
            case PLAYERS -> 0xFFFFFF00;  // yellow
            case NEUTRAL -> 0xFF30FF30;  // green
            default -> 0xFF30C0FF;       // blue: blocks and everything else
        };
        Object key = nearest != null ? nearest : pos;
        marks.put(key, new Mark(nearest, pos, color, System.currentTimeMillis() + LIFETIME_MS));
    }

    private void draw() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != lastLevel) { marks.clear(); lastLevel = mc.level; }
        long now = System.currentTimeMillis();
        marks.values().removeIf(m -> m.expires() < now || (m.entity() != null && m.entity().isRemoved()));
        for (Mark m : marks.values()) {
            AABB box = m.entity() != null ? m.entity().getBoundingBox() : new AABB(m.pos());
            Gizmos.cuboid(box, GizmoStyle.stroke(m.color(), 2.5f)).setAlwaysOnTop();
        }
    }
}
