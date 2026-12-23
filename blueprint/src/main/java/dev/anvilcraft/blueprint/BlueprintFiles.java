package dev.anvilcraft.blueprint;

import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtException;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.ReportedNbtException;
import net.minecraft.nbt.Tag;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;

/// 在指定目录内读写蓝图，文件名只能是单个路径分量，写入不覆盖已有文件。
///
/// @param directory 由宿主选择的可信目录
public record BlueprintFiles(Path directory) {
    private static final int MAX_BYTES = 2 * 1024 * 1024;
    private static final int NBT_BUDGET = 16 * 1024 * 1024;

    /// 固定蓝图目录的绝对路径。
    public BlueprintFiles {
        directory = directory.toAbsolutePath().normalize();
    }

    /// 读取原始或 GZIP 压缩的 `.nbt` 和 `.litematic`，分别限制输入长度和 NBT 开销。
    ///
    /// @param name 含后缀的文件名
    /// @return 已验证的快照
    /// @throws IOException 文件不可读、超过限制或数据不合法时抛出
    public Blueprint read(String name) throws IOException {
        Path file = this.resolve(name);
        if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
            throw new IOException("蓝图文件不存在：" + name);
        }
        try (var input = Files.newInputStream(file, LinkOption.NOFOLLOW_LINKS)) {
            byte[] bytes = input.readNBytes(MAX_BYTES + 1);
            if (bytes.length > MAX_BYTES) {
                throw new IOException("蓝图文件超过 2 MiB");
            }
            var stream = new ByteArrayInputStream(bytes);
            var budget = NbtAccounter.create(NBT_BUDGET);
            if (bytes.length > 0 && bytes[0] == Tag.TAG_COMPOUND) {
                return BlueprintNbt.read(NbtIo.read(new DataInputStream(stream), budget));
            }
            var tag = NbtIo.readCompressed(stream, budget);
            return BlueprintNbt.read(tag);
        } catch (NbtException | ReportedNbtException | IllegalArgumentException exception) {
            throw new IOException("无法解析蓝图：" + name, exception);
        }
    }

    /// 导出为结构 NBT。先在同目录完成压缩和大小检查，再移到目标路径。
    ///
    /// @param name 以 `.nbt` 结尾的文件名
    /// @param blueprint 待保存的快照
    /// @throws IOException 目标已存在、文件过大或写入失败时抛出
    public void write(String name, Blueprint blueprint) throws IOException {
        Path target = this.resolve(name);
        if (!name.endsWith(".nbt")) {
            throw new IOException("只能导出 .nbt 文件");
        }
        Files.createDirectories(this.directory);
        Path temporary = Files.createTempFile(this.directory, "blueprint-", ".tmp");
        try {
            var tag = BlueprintNbt.write(blueprint);
            if (tag.sizeInBytes() > NBT_BUDGET) {
                throw new IOException("蓝图解压后超过 NBT 限额");
            }
            NbtIo.writeCompressed(tag, temporary);
            if (Files.size(temporary) > MAX_BYTES) {
                throw new IOException("蓝图文件超过 2 MiB");
            }
            Files.move(temporary, target);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    private Path resolve(String name) throws IOException {
        if (name.length() > 128 || !name.matches("[\\p{L}\\p{N}_-][\\p{L}\\p{N}_. -]*\\.(nbt|litematic)")) {
            throw new IOException("蓝图文件名无效：" + name);
        }
        return this.directory.resolve(name);
    }
}
