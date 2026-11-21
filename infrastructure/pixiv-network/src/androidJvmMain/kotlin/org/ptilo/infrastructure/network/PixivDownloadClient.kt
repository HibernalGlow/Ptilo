package org.ptilo.infrastructure.network

import okhttp3.OkHttpClient
import org.ptilo.core.domain.DownloadGateway
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.infrastructure.network.shaft.ShaftDownloadAdapter

class PixivDownloadClient(
    httpClientFactory: (PtiloSettings) -> OkHttpClient = PixivNetworkFactory::createImageClient
) : DownloadGateway by ShaftDownloadAdapter(httpClientFactory)
