package io.github.hypertoolspro.xposed.renderer

import io.github.hypertoolspro.xposed.template.core.models.IslandViewModel

data class RendererContext(
    val vm: IslandViewModel,
    val payload: RendererPayload = EmptyRendererPayload,
)
