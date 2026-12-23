package dev.anvilcraft.blueprinttest;

import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/// 建筑杖动作注册表，使用资源标识符避免通过枚举序号传输协议状态。
final class RodActionRegistry {
    private static final Map<Identifier, RodActionType> ACTIONS = new LinkedHashMap<>();

    static final RodActionType CANCEL = register("cancel", true, BlueprintSession::cancelAction);
    static final RodActionType ROTATE = register("rotate", true, BlueprintSession::rotateAction);
    static final RodActionType MIRROR = register("mirror", true, BlueprintSession::mirrorAction);
    static final RodActionType CONFIRM = register("confirm", true, BlueprintSession::confirmAction);
    static final RodActionType UNDO = register("undo", false, BlueprintSession::undoAction);

    private RodActionRegistry() {
    }

    static RodActionType register(String path, boolean requiresPending, RodActionExecutor executor) {
        return register(AnvilBlueprintTest.id("rod_action/" + path), requiresPending, executor);
    }

    static RodActionType register(Identifier id, boolean requiresPending, RodActionExecutor executor) {
        Objects.requireNonNull(id, "id");
        if (ACTIONS.containsKey(id)) {
            throw new IllegalArgumentException("重复的建筑杖动作：" + id);
        }
        var action = new RodActionType(id, requiresPending, executor);
        ACTIONS.put(id, action);
        return action;
    }

    @Nullable
    static RodActionType get(Identifier id) {
        return ACTIONS.get(id);
    }

    static Collection<RodActionType> all() {
        return Collections.unmodifiableCollection(ACTIONS.values());
    }
}
