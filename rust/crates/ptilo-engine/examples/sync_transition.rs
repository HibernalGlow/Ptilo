use ptilo_engine::{LocalEngine,VendorPixivService,cloud_and_oauth::*,ptilo_compat_sync::*,sync_backup_domains::SyncIncludeFlags};
use serde_json::json;
#[tokio::main]
async fn main(){
 let folder=std::path::PathBuf::from(std::env::var("DAV_BACKUP").unwrap());
 let db=LocalEngine::open(std::path::Path::new(&std::env::var("DAV_CHECK_DB").unwrap())).unwrap();
 let (cfg,secrets,local)=db.load_sync_state().unwrap();
 let new=json!({"provider":"GITHUB","githubRepo":"HibernalGlow/ptilo-sync-backup","githubFilePath":"ptilo-sync.json","githubBranch":"main","githubUseCli":true,"githubUseVault":false});
 let now=db.clock_now_ms();
 if std::env::var("ACTIVATE").is_ok(){
    let remote=fetch_remote_sync_snapshot(&new,&secrets).await.unwrap().unwrap();
    assert!(remote.to_string().contains("si_(arknights)"));
    let svc=VendorPixivService::with_local_engine(db);
    assert_eq!(svc.dispatch_json("sync.config.save",&new).await.unwrap()["ok"],true);
    let result=svc.dispatch_json("sync.now",&json!({})).await.unwrap();
    println!("active ok={} direction={} local={} remote={} conflicts={} dirty={}",result["ok"],result["data"]["direction"],result["data"]["localChanged"],result["data"]["remoteChanged"],result["data"]["conflictsResolved"],result["data"]["localDirtyDuringSync"]);
    return;
 }
 assert_eq!(cfg["provider"],"WEBDAV");
 assert!(fetch_remote_sync_snapshot(&new,&secrets).await.unwrap().is_none());
 let remote=fetch_remote_sync_snapshot(&cfg,&secrets).await.unwrap().unwrap();
 let local=serde_json::from_str(&local).unwrap();
 let base=db.load_sync_base_snapshot().unwrap().map(|s|serde_json::from_str(&s).unwrap());
 let flags=SyncIncludeFlags::from_config_and_params(&cfg,&json!({}));
 let (out,wire)=merge_sync_snapshots_with_flags(base.as_ref(),&local,Some(&remote),SyncConflictPolicy::from_config(&cfg),flags,now);
 let env=build_cmp_sync_envelope_value(&wire,None,now);
 assert!(env.to_string().contains("si_(arknights)"));
 let data=encode_gzip_json(&env).unwrap();
 std::fs::write(folder.join("filtered.gz"),&data).unwrap();
 println!("direction={} bytes={} local={} remote={} conflicts={}",out.direction,data.len(),out.local_changed,out.remote_changed,out.conflicts_resolved);
}
