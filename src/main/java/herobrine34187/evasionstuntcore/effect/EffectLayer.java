package herobrine34187.evasionstuntcore.effect;

import com.google.gson.JsonObject;

/**
 * One visual layer of an effect spec (type + raw JSON parameters).
 * 特效规格里的一层（类型 + 原始 JSON 参数）。
 *
 * <p>Parameters stay raw on purpose so new layer types can be added without new record types.
 * <p>参数保留为原始 JSON，新增层类型时无需新增 record 类型。
 *
 * <p>Created 2026-12-09.
 * <p>2026-12-09 创建。
 */
public record EffectLayer(String type, JsonObject params) {
}
