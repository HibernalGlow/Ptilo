use ptilo_domain::RankingDimension;
use serde::{Deserialize, Serialize};

pub const PIXIV_AUTH_BASE: &str = "https://oauth.secure.pixiv.net/auth/token";
pub const PIXIV_LOGIN_URL: &str = "https://app-api.pixiv.net/web/v1/login";
pub const PIXIV_APP_API_BASE: &str = "https://app-api.pixiv.net";
pub const PIXIV_CLIENT_ID: &str = "MOBrBDS8blbauoSck0ZfDbtuzpyT";

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct PkceLoginRequest {
    pub code_verifier: String,
    pub code_challenge: String,
    pub login_url: String,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct RefreshTokenForm {
    pub client_id: String,
    pub grant_type: String,
    pub refresh_token: String,
    pub include_policy: bool,
}

impl RefreshTokenForm {
    pub fn new(refresh_token: impl Into<String>) -> Self {
        Self {
            client_id: PIXIV_CLIENT_ID.into(),
            grant_type: "refresh_token".into(),
            refresh_token: refresh_token.into(),
            include_policy: true,
        }
    }
}

pub fn build_pkce_login_request(
    code_verifier: impl Into<String>,
    code_challenge: impl Into<String>,
) -> PkceLoginRequest {
    let code_verifier = code_verifier.into();
    let code_challenge = code_challenge.into();
    let login_url = format!(
        "{PIXIV_LOGIN_URL}?code_challenge={code_challenge}&code_challenge_method=S256&client=pixiv-android"
    );
    PkceLoginRequest {
        code_verifier,
        code_challenge,
        login_url,
    }
}

pub fn build_ranking_endpoint(
    dimension: RankingDimension,
    date: Option<&str>,
    offset: usize,
) -> String {
    let mut url = format!(
        "{PIXIV_APP_API_BASE}/v1/illust/ranking?filter=for_ios&mode={}",
        dimension.api_mode()
    );
    if let Some(d) = date
        && !d.trim().is_empty()
    {
        url.push_str("&date=");
        url.push_str(d.trim());
    }
    if offset > 0 {
        url.push_str(&format!("&offset={offset}"));
    }
    url
}

/// Filters spam/promotional comments aligned with `upstream/pixiv-shaft` comment guardrails.
pub fn is_spam_comment(comment: &str) -> bool {
    let trimmed = comment.trim();
    if trimmed.is_empty() {
        return true;
    }
    let lower = trimmed.to_lowercase();
    let spam_markers = ["http://", "https://", "t.me/", "discord.gg/", "vx:", "加v"];
    spam_markers.iter().any(|m| lower.contains(m))
}
