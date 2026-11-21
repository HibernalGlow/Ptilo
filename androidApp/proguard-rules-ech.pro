# Conscrypt queries this policy reflectively before sending the ClientHello.
-keep class com.mrl.pixiv.common.network.PixivEchTrustManager {
    public org.conscrypt.NetworkSecurityPolicy getNetworkSecurityPolicy();
}
