//! TLS client configuration builders and TLS error-chain helpers for the Pixiv direct transport.
//! Re-exported from `direct_tls` so existing `crate::direct_tls::*` imports keep working.

use std::error::Error as StdError;
use std::sync::{Arc, OnceLock};

use ptilo_contracts::PtiloError;
use rustls::client::danger::{HandshakeSignatureValid, ServerCertVerified, ServerCertVerifier};
use rustls::client::{EchConfig, EchMode};
use rustls::crypto::CryptoProvider;
use rustls::crypto::aws_lc_rs::{default_provider, hpke::ALL_SUPPORTED_SUITES};
use rustls::internal::msgs::codec::Codec;
use rustls::pki_types::{CertificateDer, EchConfigListBytes, ServerName, UnixTime};
use rustls::{
    ClientConfig, DigitallySignedStruct, Error as TlsError, RootCertStore, SignatureScheme,
};

pub const DEFAULT_PIXIV_UA: &str = "PixivAndroidApp/5.0.234 (Android 11; Pixel 5)";
pub const PIXIV_REFERER: &str = "https://app-api.pixiv.net/";

static WEB_ROOT_STORE: OnceLock<RootCertStore> = OnceLock::new();
static CRYPTO_PROVIDER: OnceLock<Arc<CryptoProvider>> = OnceLock::new();

pub fn crypto_provider() -> Arc<CryptoProvider> {
    Arc::clone(CRYPTO_PROVIDER.get_or_init(|| Arc::new(default_provider())))
}

pub fn webpki_root_store() -> RootCertStore {
    WEB_ROOT_STORE
        .get_or_init(|| {
            let mut store = RootCertStore::empty();
            for cert in webpki_root_certs::TLS_SERVER_ROOT_CERTS {
                let _ = store.add(cert.clone());
            }
            store
        })
        .clone()
}

pub fn build_standard_tls_config() -> ClientConfig {
    let mut tls = ClientConfig::builder_with_provider(crypto_provider())
        .with_safe_default_protocol_versions()
        .expect("default TLS protocol versions")
        .with_root_certificates(webpki_root_store())
        .with_no_client_auth();
    tls.alpn_protocols = vec![b"h2".to_vec(), b"http/1.1".to_vec()];
    tls
}

pub fn build_ech_tls_config(ech_config_list: &[u8]) -> Result<ClientConfig, PtiloError> {
    let ech_config = EchConfig::new(
        EchConfigListBytes::from(ech_config_list.to_vec()),
        ALL_SUPPORTED_SUITES,
    )
    .map_err(|e| PtiloError::Internal {
        message: format!("Invalid ECH config list: {e:?}"),
    })?;

    let mut tls = ClientConfig::builder_with_provider(crypto_provider())
        .with_ech(EchMode::Enable(ech_config))
        .map_err(|e| PtiloError::Internal {
            message: format!("Failed to configure rustls ECH mode: {e:?}"),
        })?
        .with_root_certificates(webpki_root_store())
        .with_no_client_auth();

    tls.enable_sni = true;
    tls.alpn_protocols = vec![b"h2".to_vec(), b"http/1.1".to_vec()];
    Ok(tls)
}

/// Builds a No-SNI TLS config pinned to HTTP/1.1 ALPN (Pixiv-Shaft strategy):
/// avoids single-connection HTTP/2 head-of-line stalls on Pixiv's `210.140.139.x` origin.
pub fn build_no_sni_tls_config_http1(verify_certs: bool) -> ClientConfig {
    let builder = ClientConfig::builder_with_provider(crypto_provider())
        .with_safe_default_protocol_versions()
        .expect("default TLS protocol versions");
    let mut tls = if verify_certs {
        builder
            .with_root_certificates(webpki_root_store())
            .with_no_client_auth()
    } else {
        builder
            .dangerous()
            .with_custom_certificate_verifier(Arc::new(NoVerifier))
            .with_no_client_auth()
    };
    tls.enable_sni = false;
    tls.alpn_protocols = vec![b"http/1.1".to_vec()];
    tls
}

pub fn build_no_sni_tls_config(verify_certs: bool) -> ClientConfig {
    build_no_sni_tls_config_http1(verify_certs)
}

/// Walks an error chain to detect `rustls::Error::ServerRejectedEncryptedClientHello`.
/// Returns `Some(Some(wire_bytes))` when the server provided retry configs, or `Some(None)`
/// when rejected without usable retry configs.
pub fn extract_ech_rejection(err: &(dyn StdError + 'static)) -> Option<Option<Vec<u8>>> {
    let mut cur: Option<&(dyn StdError + 'static)> = Some(err);
    while let Some(e) = cur {
        if let Some(tls_err) = downcast_tls_error(e)
            && let TlsError::PeerIncompatible(
                rustls::PeerIncompatible::ServerRejectedEncryptedClientHello(retry_configs),
            ) = tls_err
        {
            let encoded = retry_configs
                .as_ref()
                .filter(|list| !list.is_empty())
                .map(|list| list.get_encoding());
            return Some(encoded);
        }
        cur = e.source();
    }
    None
}

pub fn is_tls_error(err: &(dyn StdError + 'static)) -> bool {
    let mut cur: Option<&(dyn StdError + 'static)> = Some(err);
    while let Some(e) = cur {
        if downcast_tls_error(e).is_some() {
            return true;
        }
        cur = e.source();
    }
    false
}

fn downcast_tls_error<'a>(err: &'a (dyn StdError + 'static)) -> Option<&'a TlsError> {
    if let Some(tls) = err.downcast_ref::<TlsError>() {
        return Some(tls);
    }
    if let Some(io_err) = err.downcast_ref::<std::io::Error>()
        && let Some(inner) = io_err.get_ref()
    {
        return inner.downcast_ref::<TlsError>();
    }
    None
}

#[derive(Debug)]
pub(crate) struct NoVerifier;

impl ServerCertVerifier for NoVerifier {
    fn verify_server_cert(
        &self,
        _end_entity: &CertificateDer<'_>,
        _intermediates: &[CertificateDer<'_>],
        _server_name: &ServerName<'_>,
        _ocsp_response: &[u8],
        _now: UnixTime,
    ) -> Result<ServerCertVerified, TlsError> {
        Ok(ServerCertVerified::assertion())
    }

    fn verify_tls12_signature(
        &self,
        _message: &[u8],
        _cert: &CertificateDer<'_>,
        _dss: &DigitallySignedStruct,
    ) -> Result<HandshakeSignatureValid, TlsError> {
        Ok(HandshakeSignatureValid::assertion())
    }

    fn verify_tls13_signature(
        &self,
        _message: &[u8],
        _cert: &CertificateDer<'_>,
        _dss: &DigitallySignedStruct,
    ) -> Result<HandshakeSignatureValid, TlsError> {
        Ok(HandshakeSignatureValid::assertion())
    }

    fn supported_verify_schemes(&self) -> Vec<SignatureScheme> {
        vec![
            SignatureScheme::RSA_PKCS1_SHA1,
            SignatureScheme::ECDSA_SHA1_Legacy,
            SignatureScheme::RSA_PKCS1_SHA256,
            SignatureScheme::ECDSA_NISTP256_SHA256,
            SignatureScheme::RSA_PKCS1_SHA384,
            SignatureScheme::ECDSA_NISTP384_SHA384,
            SignatureScheme::RSA_PKCS1_SHA512,
            SignatureScheme::ECDSA_NISTP521_SHA512,
            SignatureScheme::RSA_PSS_SHA256,
            SignatureScheme::RSA_PSS_SHA384,
            SignatureScheme::RSA_PSS_SHA512,
            SignatureScheme::ED25519,
            SignatureScheme::ED448,
        ]
    }
}
