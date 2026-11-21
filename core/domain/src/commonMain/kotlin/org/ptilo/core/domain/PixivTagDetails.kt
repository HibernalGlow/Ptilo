package org.ptilo.core.domain

import org.ptilo.core.contracts.WorkTagDto

fun Iterable<PixivTag>.toWorkTagDetails(): List<WorkTagDto> = mapNotNull { tag ->
    tag.name.takeIf { it.isNotBlank() }?.let { WorkTagDto(it, tag.translatedName) }
}
