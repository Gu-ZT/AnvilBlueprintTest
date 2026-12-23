package dev.anvilcraft.blueprinttest;

import dev.anvilcraft.lib.v2.rpc.IRemoteCallableValidator;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.lang.reflect.Method;

/// 只接受服务端主动下发的蓝图反馈。
public final class ClientboundValidator implements IRemoteCallableValidator {
    @Override
    public boolean validate(IPayloadContext context, Method method, Object[] arguments) {
        return context.flow().isClientbound();
    }
}
