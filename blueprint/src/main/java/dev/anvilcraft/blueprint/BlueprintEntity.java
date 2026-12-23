package dev.anvilcraft.blueprint;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

/// 独立记录实体的连续坐标与附着格，保留画等悬挂实体的定位信息。
///
/// @param pos 相对于蓝图原点的位置
/// @param blockPos 附着格或实体脚下的格子
/// @param data 带有实体类型 `id` 的存档数据
public record BlueprintEntity(Vec3 pos, BlockPos blockPos, CompoundTag data) {
    /// 排除不能序列化的实体和非有限坐标；乘客必须作为单独条目保存。
    public BlueprintEntity {
        var type = Identifier.tryParse(data.getStringOr("id", ""));
        if (type == null || !BuiltInRegistries.ENTITY_TYPE.containsKey(type)
            || !BuiltInRegistries.ENTITY_TYPE.getValue(type).canSerialize() || !pos.isFinite()) {
            throw new IllegalArgumentException("无效的蓝图实体：" + type + " @ " + pos);
        }
        blockPos = blockPos.immutable();
        data = data.copy();
        data.remove("Passengers");
    }

    /// 读取时复制标签，避免生成新实体的过程污染快照。
    ///
    /// @return 实体标签副本
    @Override
    public CompoundTag data() {
        return this.data.copy();
    }
}
