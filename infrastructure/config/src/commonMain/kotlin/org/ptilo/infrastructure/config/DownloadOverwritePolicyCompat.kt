package org.ptilo.infrastructure.config

import org.ptilo.core.domain.download.OverwritePolicy

/**
 * 下载覆盖策略的字符串兼容解析（从 ShaftSettingsCompat 拆出以保持单文件职责清晰）。
 * 上游 Settings JSON 以枚举名存储，这里做大小写与空白容错，无法识别时返回 null 交由调用方回退默认值。
 */
internal fun downloadOverwritePolicy(value: String?): OverwritePolicy? =
    OverwritePolicy.entries.firstOrNull { it.name.equals(value?.trim(), ignoreCase = true) }
