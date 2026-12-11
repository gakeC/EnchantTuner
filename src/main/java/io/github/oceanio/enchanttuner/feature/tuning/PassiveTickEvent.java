package io.github.oceanio.enchanttuner.feature.tuning;

// ===== 特殊武器エンチャント（2026-12-10追加） =====

import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

/**
 * 特殊武器エンチャント用の疑似イベント。
 * TuningFeature が一定間隔でオンライン全員ぶん生成し、
 * EffectTrigger.PASSIVE_TICK と一緒に TuningService.dispatchEffects へ渡す。
 * ハンドラはこのイベントから所持プレイヤーを取得できる。
 */
public final class PassiveTickEvent extends Event {
    private static final HandlerList HANDLERS = new HandlerList();

    private final Player player;

    public PassiveTickEvent(Player player) {
        this.player = player;
    }

    public Player getPlayer() {
        return player;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
