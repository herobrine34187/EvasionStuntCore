package herobrine34187.evasionstuntcore.integration.kubejs;

import dev.latvian.mods.kubejs.event.EventGroupRegistry;
import dev.latvian.mods.kubejs.plugin.KubeJSPlugin;
import dev.latvian.mods.kubejs.script.BindingRegistry;
import dev.latvian.mods.kubejs.script.ScriptType;
import herobrine34187.evasionstuntcore.EvasionStuntCore;
import herobrine34187.evasionstuntcore.core.ScriptHooks;

/**
 * KubeJS plugin entry point, discovered through {@code kubejs.plugins.txt}.
 * 通过 {@code kubejs.plugins.txt} 被发现的 KubeJS 插件入口。
 *
 * <p>This class is only ever loaded by KubeJS itself, so the lib keeps working when KubeJS is absent.
 * <p>本类只由 KubeJS 加载，因此无 KubeJS 时本库照常工作。
 *
 * <p>Created 2026-12-09.
 * <p>2026-12-09 创建。
 */
public final class EvasionStuntCoreKubePlugin implements KubeJSPlugin {
    @Override
    public void init() {
        // Install the script veto hook; core code never references KubeJS types.
        // 安装脚本否决钩子；核心代码不引用任何 KubeJS 类型。
        ScriptHooks.setSignalHook(StuntKubeEvents::postSignal);
        EvasionStuntCore.LOG.info("[EvasionStuntCore] KubeJS integration enabled (StuntEvents + StuntCore)");
    }

    @Override
    public void registerEvents(EventGroupRegistry registry) {
        registry.register(StuntKubeEvents.GROUP);
    }

    @Override
    public void registerBindings(BindingRegistry bindings) {
        // StuntCore is server-only (StuntApi needs a ServerLevel), so keep it out of STARTUP/CLIENT scopes.
        // StuntCore 仅服务端可用（StuntApi 需要 ServerLevel），因此不注入 STARTUP / CLIENT 作用域。
        // Changed 2026-12-09 / 2026-12-09 变更。
        if (bindings.type() == ScriptType.SERVER) {
            bindings.add("StuntCore", StuntKubeBindings.INSTANCE);
        }
    }
}
