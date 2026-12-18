#[test]
fn completion_is_one_durable_step_and_retains_forward_history() {
    let c = mem_conn();
    let run = |method, mut args: Value| {
        args["accountId"] = json!(10);
        args["includeState"] = json!(true);
        call(&c, method, args)
    };
    let first = run(
        "quick_review.start_batch",
        json!({"candidates":["a","b","c","d"]}),
    );
    for (id, status) in [("a", "viewed"), ("b", "read"), ("c", "skipped")] {
        run("quick_review.mark", json!({"workId":id, "status":status}));
    }
    run(
        "quick_review.save_viewport",
        json!({"batchId":first["currentBatch"]["id"], "scrollIndex":2, "scrollOffset":311}),
    );
    let marked = run("quick_review.mark_batch_read", json!({}));
    assert_eq!(marked["marked"], 2);
    assert_eq!(marked["state"]["undoStack"].as_array().unwrap().len(), 4);
    assert_eq!(
        run("quick_review.mark_batch_read", json!({}))["changed"],
        false
    );
    run("quick_review.start_batch", json!({"candidates":["e"]}));
    assert_eq!(
        call(&c, "quick_review.undo", json!({"accountId":11}))["undone"],
        false
    );
    let restored = run("quick_review.undo", json!({}));
    assert_eq!(restored["batchIndex"], 1);
    assert_eq!(restored["currentBatch"]["scrollOffset"], 311);
    assert_eq!(restored["canGoNextSavedBatch"], true);
    assert_eq!(
        restored["state"]["statuses"],
        json!({"a":"viewed","b":"read","c":"skipped","d":"unread"})
    );
    assert_eq!(
        run("quick_review.undo", json!({}))["state"]["statuses"]["c"],
        "unread"
    );
}

#[test]
fn in_place_and_already_read_completion() {
    let c = mem_conn();
    let run = |method, args| call(&c, method, args);
    run("quick_review.start_batch", json!({"candidates":["1"]}));
    let batch = run("quick_review.start_batch", json!({"candidates":["2"]}));
    run("quick_review.mark_batch_read", json!({}));
    let result = run("quick_review.undo", json!({}));
    assert_eq!(result["batchIndex"], 2);
    assert_eq!(result["reviewedCount"], 0);
    run("quick_review.mark_batch_read", json!({}));
    let origin = batch["currentBatch"]["id"].clone();
    run(
        "quick_review.start_batch",
        json!({"candidates":["3"],"undoFromBatchId":origin}),
    );
    let result = run("quick_review.undo", json!({}));
    assert_eq!(result["batchIndex"], 2);
    assert_eq!(result["reviewedCount"], 1);
    let result = run(
        "quick_review.save_preferences",
        json!({"preferences":{"batchSize":20}}),
    );
    assert_eq!(result["canUndo"], false);
}

#[test]
fn expired_completion_does_not_target_another_batch() {
    let c = mem_conn();
    call(
        &c,
        "quick_review.start_batch",
        json!({"candidates":["one"]}),
    );
    call(&c, "quick_review.mark_batch_read", json!({}));
    for i in 0..MAX_BATCH_HISTORY {
        call(
            &c,
            "quick_review.start_batch",
            json!({"candidates":[i.to_string()]}),
        );
    }
    let result = call(&c, "quick_review.undo", json!({}));
    assert_eq!(result["undone"], false);
    assert_eq!(result["canUndo"], false);
}
