use ptilo_cli::PtiloCliModule;
use venire_cli_core::{CliHost, MountMode};

fn build_host() -> CliHost {
    let mut host = CliHost::new(
        "ptilo",
        "Ptilo 独立 CLI（单 Rust ptilo-engine + Freya 共享目录）",
        env!("CARGO_PKG_VERSION"),
    );
    host.mount_module(Box::new(PtiloCliModule), MountMode::RootPromoted);
    host
}

#[tokio::main]
async fn main() {
    let code = build_host().run_with_args(std::env::args_os()).await;
    std::process::exit(code);
}

#[cfg(test)]
mod tests {
    use super::*;

    #[tokio::test]
    async fn ptilo_standalone_promotes_module_commands_to_root() {
        let catalog = build_host().export_schema_catalog();
        let preset_cmd = catalog["commands"]
            .as_array()
            .unwrap()
            .iter()
            .find(|c| c["id"] == "ptilo.preset.export")
            .expect("ptilo.preset.export must be mounted");
        assert_eq!(
            preset_cmd["cli_path"],
            serde_json::json!(["preset", "export"])
        );

        let tmp = std::env::temp_dir().join(format!("ptilo_standalone_cli_{}", std::process::id()));
        let _ = std::fs::remove_dir_all(&tmp);
        let code = build_host()
            .run_with_args([
                "ptilo",
                "--format",
                "json",
                "--freya-root",
                tmp.to_str().unwrap(),
                "storage",
                "status",
            ])
            .await;
        assert_eq!(code, 0);
        let _ = std::fs::remove_dir_all(&tmp);
    }
}
