//! 第 3 层用户标签词典数据与本地组织标签同步域。
//!
//! 仅同步 `.freya/projects/ptilo/database/ptilo_tag_user.db` 中的用户持久资产
//! （`user_tag_overrides`、`user_tag_aliases`、`bookmark_local_tags` 及 `user_sync_tombstones`）；
//! 严禁同步第 1/2 层共享只读词典或瞬时 `online_tag_cache`/`observed_archive_tags`。

use ptilo_contracts::PtiloError;
use ptilo_dictionary::DictionaryStore;
use serde_json::Value;

use crate::dictionary_rpc::map_dict_error;

pub fn load_tag_dictionary_user_value(dict: &DictionaryStore) -> Result<Value, PtiloError> {
    dict.export_user_sync_state().map_err(map_dict_error)
}

pub fn restore_tag_dictionary_user(
    dict: &DictionaryStore,
    val: &Value,
) -> Result<usize, PtiloError> {
    dict.apply_user_sync_state(val).map_err(map_dict_error)
}
