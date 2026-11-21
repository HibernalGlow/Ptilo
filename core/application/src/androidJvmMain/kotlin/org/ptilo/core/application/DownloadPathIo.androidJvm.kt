package org.ptilo.core.application

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal actual suspend fun <T> onDownloadPathIo(operation: () -> T): T = withContext(Dispatchers.IO) { operation() }
