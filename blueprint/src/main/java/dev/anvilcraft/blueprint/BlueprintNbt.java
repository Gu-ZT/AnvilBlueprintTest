package dev.anvilcraft.blueprint;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.ticks.TickPriority;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Optional;

/// 原版结构 NBT 与铁砧工艺 `26.1` 蓝图的编解码器。读入旧调色板时不修改原标签。
public final class BlueprintNbt {
    private static final String TICKS = "anvilcraft:scheduled_ticks";
    private static final String CAPTURED = "anvilcraft:captured_at";
    private static final String REPLACED = "anvilcraft:replaced_part";

    private BlueprintNbt() {
    }

    /// 按内容识别 Litematica 和结构 NBT。原版多调色板结构使用第一组状态。
    ///
    /// @param root 已解压的根标签
    /// @return 经过边界和注册表检查的蓝图
    /// @throws IllegalArgumentException 数据损坏、超限或引用了未注册类型时抛出
    public static Blueprint read(CompoundTag root) {
        if (root.contains("Regions")) {
            return Litematica.read(compound(root, "Regions"));
        }
        if (!root.contains("blocks")) {
            throw invalid("blocks");
        }
        BlockPos size = position(root, "size");
        Blueprint.checkSize(size);
        ListTag states = root.getList("palette").orElseGet(() -> root.getListOrEmpty("palettes").getListOrEmpty(0));
        var palette = palette(states);
        var blocks = new ArrayList<BlueprintBlock>();
        for (var value : list(root, "blocks", Blueprint.volume(size))) {
            var entry = compound(value);
            int index = integer(entry, "state");
            if (index < 0 || index >= palette.size()) {
                throw new IllegalArgumentException("无效的方块状态索引：" + index);
            }
            Optional<BlockState> replaced = Optional.ofNullable(entry.get(REPLACED)).map(BlueprintNbt::state);
            var data = Optional.ofNullable(entry.get("nbt")).map(BlueprintNbt::compound);
            blocks.add(new BlueprintBlock(position(entry, "pos"), palette.get(index), data, replaced));
        }
        var entities = new ArrayList<BlueprintEntity>();
        for (var value : list(root, "entities", Blueprint.MAX_CELLS)) {
            var entry = compound(value);
            entities.add(new BlueprintEntity(vector(entry, "pos"), position(entry, "blockPos"), compound(entry, "nbt")));
        }
        var ticks = new ArrayList<BlueprintTick>();
        for (var value : list(root, TICKS, Blueprint.MAX_TICKS)) {
            var entry = compound(value);
            var type = identifier(entry.getStringOr("type", ""));
            var priority = TickPriority.byValue(entry.getIntOr("priority", 0));
            var pos = entry.read("pos", BlockPos.CODEC).orElseThrow(() -> invalid("pos"));
            ticks.add(new BlueprintTick(pos, type, entry.getIntOr("delay", 0), priority,
                entry.getBooleanOr("fluid", false), entry.getLongOr("order", 0L)));
        }
        return new Blueprint(size, blocks, entities, ticks, root.getLongOr(CAPTURED, 0L));
    }

    static List<BlockState> palette(ListTag tags) {
        if (tags.isEmpty() || tags.size() > Blueprint.MAX_CELLS) {
            throw invalid("palette");
        }
        return tags.stream().map(BlueprintNbt::state).toList();
    }

    private static BlockState state(Tag value) {
        var tag = value.asCompound().orElseGet(CompoundTag::new);
        String name = tag.getStringOr("id", tag.getStringOr("Name", value.asString().orElse("")));
        var id = identifier(name);
        if (!BuiltInRegistries.BLOCK.containsKey(id)) {
            throw new IllegalArgumentException("未注册的方块：" + id);
        }
        var current = new CompoundTag();
        current.putString("id", id.toString());
        var properties = tag.getCompound("properties").or(() -> tag.getCompound("Properties"));
        properties.ifPresent(data -> current.put("properties", data));
        return NbtUtils.readBlockState(BuiltInRegistries.BLOCK, current);
    }

    static Identifier identifier(String name) {
        var id = Identifier.tryParse(name);
        if (id == null || id.getPath().isEmpty()) {
            throw invalid("id: " + name);
        }
        if (id.equals(Identifier.withDefaultNamespace("chain"))) {
            return Identifier.withDefaultNamespace("iron_chain");
        }
        return id;
    }

    static CompoundTag compound(CompoundTag parent, String name) {
        return parent.getCompound(name).orElseThrow(() -> invalid(name));
    }

    static CompoundTag compound(Tag entry) {
        return entry.asCompound().orElseThrow(() -> invalid("compound"));
    }

    static int integer(CompoundTag entry, String key) {
        if (entry.get(key) instanceof IntTag integer) {
            return integer.value();
        }
        throw invalid(key);
    }

    static ListTag list(CompoundTag entry, String key, int limit) {
        if (!entry.contains(key)) {
            return new ListTag();
        }
        var values = entry.getList(key).orElseThrow(() -> invalid(key));
        if (values.size() > limit) {
            throw invalid(key);
        }
        return values;
    }

    private static BlockPos position(CompoundTag tag, String key) {
        ListTag coordinates = list(tag, key, 3);
        if (coordinates.size() != 3 || !(coordinates.get(0) instanceof IntTag x)
            || !(coordinates.get(1) instanceof IntTag y) || !(coordinates.get(2) instanceof IntTag z)) {
            throw invalid(key);
        }
        return new BlockPos(x.value(), y.value(), z.value());
    }

    static Vec3 vector(CompoundTag tag, String key) {
        return tag.read(key, Vec3.CODEC).orElseThrow(() -> invalid(key));
    }

    private static IllegalArgumentException invalid(String key) {
        return new IllegalArgumentException("蓝图字段无效：" + key);
    }

    /// 按方块首次出现顺序生成调色板，写出当前版本的结构标签和铁砧工艺扩展字段。
    ///
    /// @param blueprint 待保存的蓝图
    /// @return 与蓝图数据相互独立的 NBT
    public static CompoundTag write(Blueprint blueprint) {
        var root = NbtUtils.addCurrentDataVersion(new CompoundTag());
        root.put("size", coordinates(blueprint.size()));
        root.putBoolean("anvilcraft:world_coordinates", true);
        root.putLong(CAPTURED, blueprint.capturedAt());
        var indices = new LinkedHashMap<BlockState, Integer>();
        var blocks = new ListTag();
        for (var block : blueprint.blocks()) {
            var entry = new CompoundTag();
            entry.put("pos", coordinates(block.pos()));
            entry.putInt("state", indices.computeIfAbsent(block.state(), state -> indices.size()));
            block.data().ifPresent(data -> entry.put("nbt", data));
            block.replacedPart().ifPresent(part -> entry.put(REPLACED, NbtUtils.writeBlockState(part)));
            blocks.add(entry);
        }
        if (indices.isEmpty()) {
            indices.put(Blocks.AIR.defaultBlockState(), 0);
        }
        var palette = new ListTag();
        indices.keySet().forEach(state -> palette.add(NbtUtils.writeBlockState(state)));
        root.put("palette", palette);
        root.put("blocks", blocks);
        var entities = new ListTag();
        for (var entity : blueprint.entities()) {
            var entry = new CompoundTag();
            entry.store("pos", Vec3.CODEC, entity.pos());
            entry.put("blockPos", coordinates(entity.blockPos()));
            entry.put("nbt", entity.data());
            entities.add(entry);
        }
        root.put("entities", entities);
        var ticks = new ListTag();
        for (var tick : blueprint.ticks()) {
            var entry = new CompoundTag();
            entry.store("pos", BlockPos.CODEC, tick.pos());
            entry.putString("type", tick.type().toString());
            entry.putInt("delay", tick.delay());
            entry.putInt("priority", tick.priority().getValue());
            entry.putBoolean("fluid", tick.fluid());
            entry.putLong("order", tick.order());
            ticks.add(entry);
        }
        root.put(TICKS, ticks);
        return root;
    }

    private static ListTag coordinates(BlockPos pos) {
        var values = new ListTag(3);
        values.add(IntTag.valueOf(pos.getX()));
        values.add(IntTag.valueOf(pos.getY()));
        values.add(IntTag.valueOf(pos.getZ()));
        return values;
    }
}
