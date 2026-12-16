use super::*;
use tgcli_embedded::{ChatSummary, LoginStep, TelegramAccount};

#[tokio::test]
async fn telegram_offline_requests_never_create_sessions_or_return_fake_data() {
    let dir = tempfile::tempdir().unwrap();
    let service = TelegramService::new(&dir.path().join("test.db"));
    let empty = json!({});
    assert_eq!(
        service.dispatch("auth.status", &empty).await["data"]["authenticated"],
        false
    );
    for (operation, params) in [
        ("chats.list", json!({})),
        ("messages.video", json!({"chatId":1,"messageId":3})),
        ("messages.download", json!({"chatId":1,"messageId":3})),
        ("chats.search", json!({"query":"private fixture"})),
        ("chats.photo", json!({"chatId":-17})),
        (
            "messages.search",
            json!({"query":"private fixture","chatId":-1}),
        ),
        ("messages.history", json!({"chatId":1})),
        (
            "messages.discussion",
            json!({"chatId":-1000000000007_i64,"messageId":9}),
        ),
        (
            "messages.image",
            json!({"chatId":-1000000000007_i64,"messageId":9,"full":false}),
        ),
        (
            "messages.send",
            json!({"chatId":-1,"text":"private fixture"}),
        ),
    ] {
        let result = service.dispatch(operation, &params).await;
        assert_eq!(result["error"]["code"], "AUTHENTICATION_REQUIRED");
        assert_eq!(result["error"]["retryable"], false);
        assert!(!result.to_string().contains("private fixture"));
    }
    for (op, params) in [
        ("auth.submit_code", json!({"code":"fixture"})),
        ("auth.submit_password", json!({"password":"fixture"})),
    ] {
        let result = service.dispatch(op, &params).await;
        assert_eq!(result["error"]["code"], "LOGIN_CHALLENGE_REQUIRED");
        assert!(!result.to_string().contains("fixture"));
    }
    assert_eq!(
        service.dispatch("auth.logout", &empty).await["data"]["loggedOut"],
        true
    );
    assert_eq!(dir.path().read_dir().unwrap().count(), 0);
}

#[tokio::test]
async fn telegram_validates_before_connecting_and_fails_closed_in_memory() {
    let service = TelegramService::new(Path::new(":memory:"));
    assert!(service.session_path.is_none());
    for (op, params) in [
        ("auth.request_code", json!({"phone":"invalid"})),
        ("auth.submit_code", json!({"code":"  "})),
        ("chats.list", json!({"limit":0})),
        ("messages.video", json!({"chatId":1,"messageId":0})),
        ("messages.video.close", json!({"id":""})),
        ("messages.download", json!({"chatId":1,"messageId":0})),
        ("messages.download", json!({"chatId":0,"messageId":3})),
        ("messages.download", json!({"chatId":1,"messageId":3,"rootDir":123})),
        ("chats.list", json!({"limit":101})),
        ("messages.history", json!({"chatId":0})),
        ("messages.discussion", json!({"chatId":1,"messageId":0})),
        ("messages.discussion", json!({"chatId":1,"messageId":2,"limit":101})),
        (
            "messages.history",
            json!({"chatId":1,"beforeMessageId":2147483648_i64}),
        ),
        ("messages.history", json!({"chatId":1,"beforeMessageId":-1})),
        (
            "messages.send",
            json!({"chatId":-1000000000000_i64,"text":"fixture"}),
        ),
        ("messages.send", json!({"chatId":1,"text":"  "})),
        ("messages.search", json!({"query":"fixture","chatId":"1"})),
        ("messages.search", json!({"query":"fixture","chatId":null})),
    ] {
        assert_eq!(
            service.dispatch(op, &params).await["error"]["code"],
            "INVALID_ARGUMENT"
        );
    }
    assert_eq!(
        service
            .dispatch("auth.request_code", &json!({"phone":"+12345678"}))
            .await["error"]["code"],
        "STORAGE_UNAVAILABLE"
    );
    assert_eq!(
        service.dispatch("unknown", &json!({})).await["error"]["code"],
        "NOT_FOUND"
    );
}

#[test]
fn telegram_preserves_input_and_typed_identifiers() {
    let params = json!({"text":"  sample\n","password":" secret ","chatId":-1000000000007_i64});
    assert!(matches!(
        Request::parse("messages.send", &params),
        Ok(Request::Send(-1000000000007, "  sample\n", None))
    ));
    assert!(matches!(
        Request::parse("messages.send", &json!({"chatId":1,"text":"hi","replyToId":42})),
        Ok(Request::Send(1, "hi", Some(42)))
    ));
    assert!(matches!(
        Request::parse("messages.edit", &json!({"chatId":1,"messageId":42,"text":"edited"})),
        Ok(Request::Edit(1, 42, "edited"))
    ));
    assert!(matches!(
        Request::parse("messages.delete", &json!({"chatId":1,"messageId":42})),
        Ok(Request::Delete(1, 42))
    ));
    assert!(matches!(
        Request::parse("messages.react", &json!({"chatId":1,"messageId":42,"emoji":"👍"})),
        Ok(Request::React(1, 42, Some("👍")))
    ));
    assert!(matches!(
        Request::parse("messages.react", &json!({"chatId":1,"messageId":42})),
        Ok(Request::React(1, 42, None))
    ));
    assert!(matches!(
        Request::parse("messages.forward", &json!({"fromChatId":1,"toChatId":-17,"messageId":42})),
        Ok(Request::Forward(1, -17, 42))
    ));
    assert!(matches!(
        Request::parse("chats.mark_read", &json!({"chatId":-17})),
        Ok(Request::MarkRead(-17))
    ));
    assert!(matches!(
        Request::parse("chats.pin", &json!({"chatId":-17,"pinned":true})),
        Ok(Request::PinChat(-17, true))
    ));
    assert!(matches!(
        Request::parse("chats.mute", &json!({"chatId":-17,"muted":false})),
        Ok(Request::MuteChat(-17, false))
    ));
    assert!(matches!(
        Request::parse("auth.submit_password", &params),
        Ok(Request::Password(" secret "))
    ));
    assert!(matches!(
        Request::parse("messages.search", &json!({"query":"term"})),
        Ok(Request::Search("term", None, 50))
    ));
    assert!(matches!(
        Request::parse("chats.photo", &json!({"chatId":-17})),
        Ok(Request::ChatPhoto(-17))
    ));
    let chat = ChatSummary {
        id: -7,
        kind: "group".into(),
        title: "title".into(),
        username: None,
        has_photo: true,
        ..Default::default()
    };
    assert_eq!(
        json!(chat),
        json!({"id":-7,"kind":"group","title":"title","username":null,"hasPhoto":true})
    );
}

#[test]
fn telegram_history_only_advertises_another_page_with_lookahead() {
    let fixture = |id| MessageSummary {
        id,
        chat_id: -12,
        sender_id: Some(12),
        sent_at_ms: 100,
        text: "sample".into(),
        reply_to_id: Some(4),
        ..Default::default()
    };
    let page = history_page(vec![fixture(9), fixture(8), fixture(7)], 2);
    assert_eq!(page["nextBeforeMessageId"], 8);
    assert_eq!(page["items"].as_array().unwrap().len(), 2);
    let first = &page["items"][0];
    for (key, value) in
        json!({"id":9,"chatId":-12,"senderId":12,"sentAtMs":100,"text":"sample","replyToId":4})
            .as_object()
            .unwrap()
    {
        assert_eq!(&first[key], value);
    }
    assert_eq!(first["work"]["summary"]["type"], "text");
    assert_eq!(first["work"]["caption"], "sample");
    assert!(history_page(vec![fixture(7), fixture(6)], 2)["nextBeforeMessageId"].is_null());
    assert!(history_page(vec![], 2)["nextBeforeMessageId"].is_null());
}

#[test]
fn telegram_authentication_steps_and_errors_have_distinct_wire_values() {
    assert_eq!(json!(LoginStep::CodeSent)["step"], "code_sent");
    assert_eq!(
        json!(LoginStep::PasswordRequired { hint: None })["step"],
        "password_required"
    );
    let account = TelegramAccount {
        user_id: 123,
        display_name: "fixture".into(),
        username: None,
    };
    let authorized = json!(LoginStep::Authorized { account });
    assert_eq!(authorized["step"], "authorized");
    assert_eq!(authorized["account"]["userId"], 123);
    for (err, code) in [
        (TelegramError::InvalidCode, "INVALID_OR_EXPIRED_CODE"),
        (TelegramError::InvalidPassword, "INVALID_PASSWORD"),
    ] {
        let result = error_payload(err, false);
        assert_eq!(result["error"]["code"], code);
        assert_eq!(result["error"]["retryable"], true);
    }
    for (err, code) in [
        (TelegramError::RateLimited, "RATE_LIMITED"),
        (TelegramError::ChatUnavailable, "CHAT_UNAVAILABLE"),
        (TelegramError::Rejected, "TELEGRAM_REJECTED"),
        (TelegramError::SendResultUnknown, "SEND_RESULT_UNKNOWN"),
    ] {
        let result = error_payload(err, true);
        assert_eq!(result["error"]["code"], code);
        assert_eq!(result["error"]["retryable"], false);
        assert_eq!(result["ok"], false);
    }
}

#[test]
fn telegram_android_private_fallback_never_uses_shared_root() {
    let root = tempfile::tempdir().unwrap();
    let private = root.path().join("internal/test.db");
    let spec = json!({"fallbackDbPath":private,"platformOverrideRoot":root.path().join("shared"),"hasStoragePermission":true});
    let path = crate::ffi::freya_desktop_storage::private_database_path(Path::new(&format!(
        "freya-init:{spec}"
    )))
    .unwrap()
    .unwrap();
    assert_eq!(
        TelegramService::new(&path).session_path.unwrap(),
        root.path().join("internal/telegram/session.db")
    );
}

#[tokio::test]
async fn telegram_generated_route_rejects_sync_wrong_domain_and_malformed_json() {
    use crate::ffi::{dispatch_json_string, dispatch_telegram};
    let sync = dispatch_json_string("telegram.messages.send", "fixture");
    assert!(sync.contains("ASYNC_BINDING_REQUIRED"));
    let wrong = dispatch_telegram("system.ping".into(), "{}".into()).await;
    assert!(wrong.contains("NOT_FOUND"));
    let invalid = dispatch_telegram("telegram.auth.submit_password".into(), "fixture".into()).await;
    assert!(invalid.contains("INVALID_JSON"));
    assert!(!invalid.contains("fixture"));
}

#[test]
fn telegram_image_requires_valid_ids_and_explicit_size() {
    for params in [
        json!({"chatId":1,"messageId":0,"full":false}),
        json!({"chatId":1,"messageId":2147483648_i64,"full":false}),
        json!({"chatId":0,"messageId":1,"full":false}),
        json!({"chatId":1,"messageId":1,"full":"yes"}),
        json!({"chatId":1,"messageId":1,"url":"file:///fixture"}),
    ] {
        assert!(matches!(
            Request::parse("messages.image", &params),
            Err("INVALID_ARGUMENT")
        ));
    }
    assert!(matches!(
        Request::parse("chats.photo", &json!({"chatId":0})),
        Err("INVALID_ARGUMENT")
    ));
    let item = MessageSummary {
        id: 9,
        chat_id: -17,
        sender_id: None,
        sent_at_ms: 0,
        reply_to_id: None,
        text: "caption".into(),
        attribution: Default::default(),
        video: None,
        image: Some(tgcli_embedded::ImageSummary {
            width: 800,
            height: 600,
            spoiler: false,
        }),
        ..Default::default()
    };
    let page = history_page(vec![item], 1);
    assert_eq!(
        page["items"][0]["image"],
        json!({"width":800,"height":600,"spoiler":false})
    );
    assert_eq!(page["items"][0]["text"], "caption");
    assert_eq!(
        image_payload(&[0, 255, 1]),
        json!({"ok":true,"data":{"bytes":"AP8B"}})
    );
}

#[test]
fn telegram_video_work_keeps_attribution_and_scopes_duplicate_numbers() {
    let make = |chat_id| {
        work::project(MessageSummary {
            id: 9,
            chat_id,
            sender_id: Some(-12),
            sent_at_ms: 1000,
            reply_to_id: None,
            text: "title\n#abc".into(),
            attribution: tgcli_embedded::Attribution {
                sender_name: Some("Sample".into()),
                forwarded_from_id: Some(78),
                tags: vec!["abc".into()],
                ..Default::default()
            },
            image: None,
            video: Some(tgcli_embedded::VideoSummary {
                width: 1280,
                height: 720,
                size_bytes: 12000000,
                duration_ms: 12000,
                spoiler: false,
            }),
            ..Default::default()
        })
    };
    let item = make(-12);
    assert_ne!(item["work"]["key"], make(12)["work"]["key"]);
    assert_eq!(item["forwardedFromId"], 78);
    let summary = &item["work"]["summary"];
    assert_eq!(summary["authorName"], "Sample");
    assert_eq!(summary["authorId"], -12);
    assert_eq!(summary["tagDetails"][0]["name"], "abc");
    assert_eq!(summary["title"], "title");
    assert_eq!(summary["type"], "video");
    assert_eq!(summary["width"], 1280);
    assert_eq!(item["work"]["caption"], "title\n#abc");
    assert!(item["work"]["summary"]["previewUrl"].is_null());
}
