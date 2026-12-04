package com.ssunday.hermeslite.chat

import com.ssunday.hermeslite.net.str
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** One model the host offers, under the provider that serves it. */
data class ModelChoice(val provider: String, val model: String)

/** The host's picker: what is set now and what can be picked. */
data class ModelOptions(val current: ModelChoice?, val choices: List<ModelChoice>)

/**
 * Reads a `model.options` result (hermes-agent tui_gateway/methods_complete.py `model.options`,
 * shape in tui_gateway/contracts/config_free_tier_control.py `ModelOptionsResult`). Pure.
 * Unconfigured providers are not listed by the host unless asked, so every row is pickable.
 */
fun parseModelOptions(result: JsonObject): ModelOptions {
    val choices = (result["providers"] as? JsonArray).orEmpty().flatMap { row ->
        val o = row as? JsonObject ?: return@flatMap emptyList()
        val slug = o["slug"].str() ?: return@flatMap emptyList()
        (o["models"] as? JsonArray).orEmpty().mapNotNull { m -> (m as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf { it.isNotBlank() }?.let { ModelChoice(slug, it) } }
    }.distinct()
    val model = result["model"].str().orEmpty()
    val current = model.takeIf { it.isNotBlank() }?.let { ModelChoice(result["provider"].str().orEmpty(), it) }
    return ModelOptions(current, choices)
}

/**
 * The `config.set` value for a model pick, as the dashboard's `/model` sends it
 * (tui_gateway/methods_config_set.py `_set_model` parses it with `parse_model_switch_args`).
 * `--session` keeps the pick to this chat; the profile default is not rewritten.
 */
fun modelSwitchValue(c: ModelChoice): String =
    if (c.provider.isBlank()) "${c.model} --session" else "${c.model} --provider ${c.provider} --session"

/** What the chip shows: the pick for the next send, else what the host runs now. */
fun shownModel(pick: ModelChoice?, options: ModelOptions?): ModelChoice? = pick ?: options?.current
