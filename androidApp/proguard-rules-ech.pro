# Conscrypt queries this policy reflectively before sending the ClientHello.
-keep class org.ptilo.infrastructure.network.PixivEchTrustManager {
    public org.conscrypt.NetworkSecurityPolicy getNetworkSecurityPolicy();
}
