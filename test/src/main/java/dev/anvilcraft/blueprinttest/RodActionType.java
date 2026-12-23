package dev.anvilcraft.blueprinttest;

import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

import java.util.Objects;

/// 可扩展的建筑杖动作定义，以稳定的资源标识符作为网络协议身份。
final class RodActionType {
    private final Identifier id;
    private final boolean requiresPending;
    private final RodActionExecutor executor;

    RodActionType(Identifier id, boolean requiresPending, RodActionExecutor executor) {
        this.id = Objects.requireNonNull(id, "id");
        this.requiresPending = requiresPending;
        this.executor = Objects.requireNonNull(executor, "executor");
    }

    Identifier id() {
        return this.id;
    }

    boolean requiresPending() {
        return this.requiresPending;
    }

    void execute(BlueprintSession session, ServerPlayer player, RodActionPacket packet) {
        this.executor.execute(session, player, packet);
    }
}
