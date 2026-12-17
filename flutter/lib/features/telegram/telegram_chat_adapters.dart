part of 'ptilo_telegram_page.dart';

TelegramUiStrings _ptiloTelegramStrings(BuildContext context) {
  final s = context.t.ptilo;
  final fallback = TelegramUiStrings.of(context);
  return TelegramUiStrings(
    title: s.title,
    chats: s.chats,
    messages: s.messages,
    allChats: fallback.allChats,
    directChats: s.user,
    groupChats: s.group,
    channels: s.channel,
    pinned: fallback.pinned,
    savedMessages: s.saved,
    userKind: s.user,
    groupKind: s.group,
    channelKind: s.channel,
    forumKind: fallback.forumKind,
    search: s.search,
    findChats: s.findChats,
    findMessages: s.findMessages,
    findInChat: s.findHere,
    readerHandoffSearch: fallback.readerHandoffSearch,
    readerHandoffArtist: fallback.readerHandoffArtist,
    saveSearchAsBubble: fallback.saveSearchAsBubble,
    chooseChat: s.choose,
    noChats: s.noChats,
    noMessages: s.noMessages,
    noResults: s.noResults,
    composeHint: s.compose,
    send: s.send,
    refresh: s.refresh,
    logout: s.logout,
    logoutConfirmTitle: s.confirmLogout,
    logoutConfirmBody: fallback.logoutConfirmBody,
    cancel: MaterialLocalizations.of(context).cancelButtonLabel,
    retry: s.retry,
    olderMessages: s.older,
    details: s.details,
    photo: s.photo,
    video: s.video,
    media: s.media,
    playVideo: s.play,
    spoilerReveal: s.spoiler,
    welcomeSubtitle: s.notice,
    phoneLabel: s.phone,
    requestCode: s.request,
    codeLabel: s.code,
    verifyCode: s.submit,
    passwordLabel: s.password,
    submitPassword: s.submit,
    backToPhone: s.restart,
    replyPrefix: (id) => s.reply(id: id),
    forwardedPrefix: (source) => s.forwarded(source: source),
    chatIdFallback: (id) => s.chatId(id: id),
    senderIdFallback: (id) => s.sender(id: id),
    unreadSummary: fallback.unreadSummary,
    chatMode: fallback.chatMode,
    waterfallMode: fallback.waterfallMode,
    feedMode: fallback.feedMode,
    noMediaWorks: fallback.noMediaWorks,
    layoutDensity: fallback.layoutDensity,
  );
}

TelegramPreviewMediaKind? _previewMediaKindFromWire(Object? raw) =>
    switch (raw) {
      'photo' => TelegramPreviewMediaKind.photo,
      'video' || 'gif' => TelegramPreviewMediaKind.video,
      'voice' || 'audio' => TelegramPreviewMediaKind.voice,
      'link' => TelegramPreviewMediaKind.link,
      'document' ||
      'sticker' ||
      'poll' ||
      'location' ||
      'contact' => TelegramPreviewMediaKind.file,
      _ => null,
    };

String? _formatByteSize(int? bytes) {
  if (bytes == null || bytes <= 0) return null;
  if (bytes >= 1024 * 1024) {
    return '${(bytes / (1024 * 1024)).toStringAsFixed(1)} MB';
  }
  if (bytes >= 1024) return '${(bytes / 1024).toStringAsFixed(0)} KB';
  return '$bytes B';
}

TelegramChatItem _toTelegramChat(_Data item, {Uint8List? avatarBytes}) {
  final id = item['id'] as int;
  final kind = TelegramChatKind.fromWire(item['kind']);
  final title = item['title'] as String? ?? '';
  return TelegramChatItem(
    id: id,
    title: title,
    kind: kind,
    username: item['username'] as String?,
    subtitle: item['subtitle'] as String?,
    lastMessagePreview: item['lastMessagePreview'] as String?,
    lastMessageTimeLabel: item['lastMessageTime'] as String?,
    lastMessageAtMs: item['lastMessageAtMs'] as int?,
    unreadCount: item['unreadCount'] as int? ?? 0,
    unreadMentionCount: item['unreadMentionCount'] as int? ?? 0,
    pinned: item['pinned'] == true || kind == TelegramChatKind.saved,
    muted: item['muted'] == true,
    archived: item['archived'] == true,
    online: item['online'] == true,
    verified: item['verified'] == true,
    scam: item['scam'] == true,
    secret: item['secret'] == true,
    typing: item['typing'] == true,
    typingLabel: item['typingLabel'] as String?,
    draftText: item['draftText'] as String?,
    lastMessageOutgoing: item['lastMessageOutgoing'] == true,
    lastMessageRead: item['lastMessageRead'] == true,
    lastMessageMediaKind: _previewMediaKindFromWire(
      item['lastMessageMediaKind'],
    ),
    pinnedMessagePreview: item['pinnedMessagePreview'] as String?,
    pinnedMessageCount: item['pinnedMessageCount'] as int? ?? 0,
    onlineCount: item['onlineCount'] as int?,
    memberCount: item['memberCount'] as int?,
    avatarBytes: avatarBytes,
    raw: item,
  );
}

TelegramMessageItem _toTelegramMessage(_Data item) {
  final imageRaw = item['image'];
  final videoRaw = item['video'];
  final docRaw = item['document'];
  final linkRaw = item['linkPreview'];
  final reactionsRaw = item['reactions'];
  TelegramMediaAttachment? image;
  TelegramMediaAttachment? video;
  TelegramDocumentAttachment? document;
  TelegramLinkPreview? linkPreview;
  if (imageRaw is _Data) {
    image = TelegramMediaAttachment(
      isVideo: false,
      width: imageRaw['width'] as int?,
      height: imageRaw['height'] as int?,
      hasSpoiler: imageRaw['spoiler'] == true,
    );
  }
  if (videoRaw is _Data) {
    video = TelegramMediaAttachment(
      isVideo: true,
      width: videoRaw['width'] as int?,
      height: videoRaw['height'] as int?,
      durationMs: videoRaw['durationMs'] as int?,
      sizeBytes: videoRaw['sizeBytes'] as int?,
      hasSpoiler: videoRaw['spoiler'] == true,
      hasCover: imageRaw is _Data,
    );
  }
  if (docRaw is _Data) {
    document = TelegramDocumentAttachment(
      fileName: docRaw['fileName'] as String? ?? 'Document',
      mimeType: docRaw['mimeType'] as String?,
      sizeLabel: _formatByteSize(docRaw['sizeBytes'] as int?),
    );
  }
  if (linkRaw is _Data) {
    linkPreview = TelegramLinkPreview(
      siteName: linkRaw['siteName'] as String? ?? '',
      title: linkRaw['title'] as String? ?? (linkRaw['url'] as String? ?? ''),
      description: linkRaw['description'] as String?,
      url: linkRaw['url'] as String?,
    );
  }
  final reactions = reactionsRaw is List
      ? [
          for (final r in reactionsRaw)
            if (r is _Data && r['emoji'] is String)
              TelegramMessageReaction(
                emoji: r['emoji'] as String,
                count: r['count'] as int? ?? 1,
                chosen: r['chosen'] == true,
              ),
        ]
      : const <TelegramMessageReaction>[];
  final entitiesRaw = item['entities'];
  final entities = entitiesRaw is List
      ? [
          for (final e in entitiesRaw)
            if (e is _Data)
              if (TelegramTextEntityKind.fromWire(e['kind']) case final kind?)
                TelegramTextEntity(
                  kind: kind,
                  offset: e['offset'] as int? ?? 0,
                  length: e['length'] as int? ?? 0,
                  url: e['url'] as String?,
                  userId: e['userId'] as int?,
                ),
        ]
      : const <TelegramTextEntity>[];
  final workRaw = item['work'];
  final summaryRaw = workRaw is _Data ? workRaw['summary'] : null;
  final tagsRaw = summaryRaw is _Data ? summaryRaw['tags'] : null;
  final tags = tagsRaw is List
      ? tagsRaw.whereType<String>().toList()
      : const <String>[];
  return TelegramMessageItem(
    id: item['id'] as int,
    chatId: item['chatId'] as int,
    sentAtMs: item['sentAtMs'] as int? ?? 0,
    senderId: item['senderId'] as int?,
    senderName: item['senderName'] as String?,
    senderRole: item['senderRole'] as String?,
    outgoing: item['outgoing'] == true,
    text: item['text'] as String? ?? '',
    entities: entities,
    replyToId: item['replyToId'] as int?,
    replyToSenderName: item['replyToSenderName'] as String?,
    replyToPreview: item['replyToPreview'] as String?,
    forwardedFromName: item['forwardedFromName'] as String?,
    views: item['views'] as int?,
    groupedId: (item['groupedId'] as num?)?.toInt(),
    image: image,
    video: video,
    document: document,
    linkPreview: linkPreview,
    reactions: reactions,
    edited: item['edited'] == true,
    read: item['read'] != false,
    pinned: item['pinned'] == true,
    mentionsMe: item['mentionsMe'] == true,
    tags: tags,
    raw: item,
  );
}
