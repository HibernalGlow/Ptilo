// sqlite3-sys (grammers-session) uses sqlite3-src solely to link SQLite.
// Use rusqlite's existing native library instead of linking a second copy.
extern crate libsqlite3_sys;
