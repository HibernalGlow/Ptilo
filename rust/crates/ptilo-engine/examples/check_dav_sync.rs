use ptilo_engine::{LocalEngine,VendorPixivService};
use serde_json::json;
#[tokio::main]
async fn main(){
 let folder=std::path::PathBuf::from(std::env::var("DAV_BACKUP").unwrap());
 let db=LocalEngine::open(std::path::Path::new(&std::env::var("DAV_CHECK_DB").unwrap())).unwrap();
 let (cfg,secrets,local)=db.load_sync_state().unwrap();
 assert_eq!(cfg["provider"],"WEBDAV");
 assert_eq!(cfg["conflictPolicy"],"MERGE_THREE_WAY");
 let url=cfg["webDavUrl"].as_str().unwrap();
 assert!(url.starts_with("https://"));
 let client=venire_sync_core::WebDavClient::new(reqwest_middleware::ClientBuilder::new(reqwest::Client::new()).build(),url,cfg["webDavUsername"].as_str().unwrap(),&secrets.webdav_password).unwrap();
 let path=cfg["webDavRemotePath"].as_str().unwrap();
 let previous=client.download(path).await.unwrap().unwrap();
 let before=ptilo_engine::ptilo_compat_sync::decode_maybe_gzip_json(&previous).unwrap();
 std::fs::write(folder.join("remote.bin"),&previous).unwrap();
 std::fs::write(folder.join("local.json"),local).unwrap();
 println!("backup {}",folder.display());
 let svc=VendorPixivService::with_local_engine(db);
 let result=svc.dispatch_json("sync.now",&json!({})).await;
 match result{
  Ok(r)=>println!("sync ok={} direction={} local={} remote={} conflicts={} dirty={} error={}",r["ok"],r["data"]["direction"],r["data"]["localChanged"],r["data"]["remoteChanged"],r["data"]["conflictsResolved"],r["data"]["localDirtyDuringSync"],r["error"]["message"]),
  Err(e)=>println!("sync error {}",e),
 }
 let current=client.download(path).await.unwrap().unwrap();
 let after=ptilo_engine::ptilo_compat_sync::decode_maybe_gzip_json(&current).unwrap();
 println!("backup bytes {} -> {}, changed={}, newer={}, contains tag={}",previous.len(),current.len(),previous!=current,after["exportedAt"].as_i64()>before["exportedAt"].as_i64(),after.to_string().contains("si_(arknights)"));
}
