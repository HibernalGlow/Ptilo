use ptilo_engine::{cloud_and_oauth::*,local_extended::*};
use rusqlite::{Connection,OpenFlags};
#[tokio::main]
async fn main() {
 let conn=Connection::open_with_flags(std::env::var("DAV_CHECK_DB").unwrap(),OpenFlags::SQLITE_OPEN_READ_ONLY).unwrap();
 let cfg=load_sync_config(&conn).unwrap();
 assert_eq!(cfg["provider"],"WEBDAV");
 assert!(cfg["webDavUrl"].as_str().unwrap().starts_with("https://"));
 let secrets=load_sync_secrets(&conn).unwrap();
 let clean=|s:String| s.split_whitespace().filter(|v| !v.contains("://") && !v.contains('@')).collect::<Vec<_>>().join(" ");
 match test_cloud_sync(&cfg,&secrets).await {Ok((ok,m))=>println!("connection {ok} {}",clean(m)),Err(e)=>println!("test error {}",clean(e.to_string()))}
 use ptilo_engine::{LocalEngine,ptilo_compat_sync::*,sync_backup_domains::SyncIncludeFlags};
 let db=LocalEngine::open(std::path::Path::new(&std::env::var("DAV_CHECK_DB").unwrap())).unwrap();
 let (_,_,s)=db.load_sync_state().unwrap();
 let local=serde_json::from_str(&s).unwrap();
 let base=db.load_sync_base_snapshot().unwrap().map(|s|serde_json::from_str(&s).unwrap());
 let now=db.clock_now_ms();
 let remote=fetch_remote_sync_snapshot(&cfg,&secrets).await.unwrap().unwrap();
 let flags=SyncIncludeFlags::from_config_and_params(&cfg,&serde_json::json!({}));
 let (out,wire)=merge_sync_snapshots_with_flags(base.as_ref(),&local,Some(&remote),SyncConflictPolicy::from_config(&cfg),flags,now);
 let env=build_cmp_sync_envelope_value(&wire,None,now);
 println!("{} local {} remote {} envelope {}",out.direction,s.len(),serde_json::to_vec(&remote).unwrap().len(),serde_json::to_vec(&env).unwrap().len());
 for (k,v) in env.as_object().unwrap(){let n=serde_json::to_vec(v).unwrap().len(); if n>200000{println!("{k} {n}");}}
 let data=encode_gzip_json(&env).unwrap();
 let base=cfg["webDavUrl"].as_str().unwrap().trim_end_matches('/');
 let path=cfg["webDavRemotePath"].as_str().unwrap().trim_start_matches('/');
 let url=format!("{base}/{path}");
 let dav=reqwest::Client::builder().redirect(reqwest::redirect::Policy::none()).build().unwrap();
 let target=|r:reqwest::RequestBuilder|r.basic_auth(cfg["webDavUsername"].as_str().unwrap(),Some(&secrets.webdav_password));
 let previous=target(dav.get(&url)).send().await.unwrap().error_for_status().unwrap().bytes().await.unwrap();
 let backup=std::path::PathBuf::from(std::env::var("DAV_BACKUP").unwrap());
 assert_eq!(std::fs::read(backup.join("remote.bin")).unwrap(),previous.as_ref());
 std::fs::write(backup.join("merged.gz"),&data).unwrap();
 let resp=target(dav.put(&url)).header("Content-Type","application/octet-stream").body(data).send().await.unwrap();
 println!("PUT {}",resp.status());
 if !resp.status().is_success(){
 let text=resp.text().await.unwrap_or_default();
 let filtered=text.replace(cfg["webDavUsername"].as_str().unwrap(),"[user]").replace(&secrets.webdav_password,"[redacted]");
 println!("message {}",filtered.chars().take(460).collect::<String>());
 }
 println!("local apply {:?}",db.apply_merged_sync_snapshot_guarded(&local,&out.merged_snapshot).map(|r|r.local_dirty_during_sync));
}
