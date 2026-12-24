package dev.anvilcraft.blueprinttest;

import org.jspecify.annotations.Nullable;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/// 蓝图命令注册表，命令树只依赖注册的命令类型而不依赖枚举常量。
final class BlueprintCommandRegistry {
    private static final Map<String, BlueprintCommandType> COMMANDS = new LinkedHashMap<>();

    static final BlueprintCommandType LOAD = register("load", BlueprintCommand::load);
    static final BlueprintCommandType SAVE = register("save", BlueprintCommand::save);
    static final BlueprintCommandType INFO = register("info", BlueprintCommand::info);
    static final BlueprintCommandType REPLACE = register("replace", BlueprintCommand::replace);
    static final BlueprintCommandType REPLACE_ALL = register("replace_all", BlueprintCommand::replaceAll);

    private BlueprintCommandRegistry() {
    }

    static BlueprintCommandType register(String name, BlueprintCommandHandler handler) {
        Objects.requireNonNull(name, "name");
        if (COMMANDS.containsKey(name)) {
            throw new IllegalArgumentException("重复的蓝图命令：" + name);
        }
        var command = new BlueprintCommandType(name, handler);
        COMMANDS.put(name, command);
        return command;
    }

    @Nullable
    static BlueprintCommandType get(String name) {
        return COMMANDS.get(name);
    }

    static Map<String, BlueprintCommandType> all() {
        return Collections.unmodifiableMap(COMMANDS);
    }
}
