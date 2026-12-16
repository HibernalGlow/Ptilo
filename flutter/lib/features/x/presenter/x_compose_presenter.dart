import 'dart:convert';
import 'dart:typed_data';

import 'package:flutter/foundation.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';

import '../../../core/ptilo_x_client.dart';

/// Mirrors Flare's `XTextLength.kt`:
/// URLs count as 23 weighted chars; BMP Latin/punctuation = 1; CJK/emoji = 2.
int xWeightedTextLength(String text) {
  var total = 0;
  final parts = text.split(RegExp(r'(\s+)'));
  var idx = 0;
  for (final part in parts) {
    if (part.startsWith('http://') || part.startsWith('https://')) {
      total += 23;
    } else {
      for (final rune in part.runes) {
        if ((rune >= 0x0000 && rune <= 0x10FF) ||
            (rune >= 0x2000 && rune <= 0x200D) ||
            (rune >= 0x2010 && rune <= 0x201F) ||
            (rune >= 0x2032 && rune <= 0x2037)) {
          total += 1;
        } else {
          total += 2;
        }
      }
    }
    idx += part.length;
    if (idx < text.length) {
      // Account for single whitespace separator between tokens.
      total += 1;
      idx += 1;
    }
  }
  return total;
}

/// Mirrors Flare's `ComposePresenter.kt`:
/// Handles post drafting, reply/quote context, weighted 280-char counter,
/// poll creation (2-4 choices + duration), conversation control, and media upload.
final class XComposePresenter extends ChangeNotifier {
  XComposePresenter({
    required this.client,
    this.replyToPost,
    this.quotePost,
  });

  final PtiloXClient client;
  final PtiloXPayload? replyToPost;
  final PtiloXPayload? quotePost;

  static const int maxWeightedLength = 280;

  String _text = '';
  bool _pollEnabled = false;
  List<String> _pollChoices = ['', ''];
  int _pollDurationMinutes = 1440; // 24 hours
  String _conversationControl = 'all'; // all | Community | ByInvitation
  final List<String> _uploadedMediaIds = [];
  bool _uploading = false;
  bool _submitting = false;
  String? _errorCode;

  String get text => _text;
  int get weightedLength => xWeightedTextLength(_text);
  int get remaining => maxWeightedLength - weightedLength;
  bool get pollEnabled => _pollEnabled;
  List<String> get pollChoices => List.unmodifiable(_pollChoices);
  int get pollDurationMinutes => _pollDurationMinutes;
  String get conversationControl => _conversationControl;
  List<String> get uploadedMediaIds => List.unmodifiable(_uploadedMediaIds);
  bool get uploading => _uploading;
  bool get submitting => _submitting;
  String? get errorCode => _errorCode;

  bool get canSubmit {
    if (_submitting || _uploading) return false;
    final hasContent = _text.trim().isNotEmpty || _uploadedMediaIds.isNotEmpty;
    if (!hasContent || weightedLength > maxWeightedLength) return false;
    if (_pollEnabled) {
      final nonEmpty = _pollChoices.where((c) => c.trim().isNotEmpty).length;
      if (nonEmpty < 2) return false;
    }
    return true;
  }

  void setText(String value) {
    _text = value;
    notifyListeners();
  }

  void togglePoll(bool enabled) {
    _pollEnabled = enabled;
    notifyListeners();
  }

  void setPollChoice(int index, String value) {
    if (index < 0 || index >= _pollChoices.length) return;
    _pollChoices = List<String>.of(_pollChoices)..[index] = value;
    notifyListeners();
  }

  void addPollChoice() {
    if (_pollChoices.length >= 4) return;
    _pollChoices = [..._pollChoices, ''];
    notifyListeners();
  }

  void removePollChoice(int index) {
    if (_pollChoices.length <= 2 || index < 0 || index >= _pollChoices.length) {
      return;
    }
    _pollChoices = List<String>.of(_pollChoices)..removeAt(index);
    notifyListeners();
  }

  void setPollDurationMinutes(int minutes) {
    _pollDurationMinutes = minutes.clamp(5, 10080);
    notifyListeners();
  }

  void setConversationControl(String mode) {
    _conversationControl = mode;
    notifyListeners();
  }

  Future<void> attachMediaBytes(
    Uint8List bytes, {
    String mimeType = 'image/jpeg',
    String? altText,
  }) async {
    if (_uploading || _uploadedMediaIds.length >= 4) return;
    _uploading = true;
    _errorCode = null;
    notifyListeners();
    try {
      final mediaId = await client.uploadMedia(
        dataBase64: base64Encode(bytes),
        mimeType: mimeType,
        altText: altText,
      );
      if (mediaId.isNotEmpty) {
        _uploadedMediaIds.add(mediaId);
      }
    } catch (e) {
      _errorCode = e is PtiloBridgeError ? e.code : 'X_UNKNOWN';
    } finally {
      _uploading = false;
      notifyListeners();
    }
  }

  void removeMediaAt(int index) {
    if (index < 0 || index >= _uploadedMediaIds.length) return;
    _uploadedMediaIds.removeAt(index);
    notifyListeners();
  }

  Future<PtiloXPayload?> submit() async {
    if (!canSubmit) return null;
    _submitting = true;
    _errorCode = null;
    notifyListeners();
    try {
      String? quoteUrl;
      if (quotePost != null) {
        final handle = quotePost!['authorHandle']?.toString() ?? 'i';
        final pid = quotePost!['id']?.toString() ?? '';
        if (pid.isNotEmpty) {
          quoteUrl = 'https://x' '.com/$handle/status/$pid';
        }
      }
      final pollList = _pollEnabled
          ? _pollChoices
              .map((c) => c.trim())
              .where((c) => c.isNotEmpty)
              .toList(growable: false)
          : const <String>[];
      return await client.publishPost(
        text: _text.trim(),
        replyToId: replyToPost?['id']?.toString(),
        quoteUrl: quoteUrl,
        mediaIds: _uploadedMediaIds,
        pollChoices: pollList,
        pollDurationMinutes: _pollEnabled ? _pollDurationMinutes : null,
        conversationControl: _conversationControl == 'all'
            ? null
            : _conversationControl,
      );
    } catch (e) {
      _errorCode = e is PtiloBridgeError ? e.code : 'X_UNKNOWN';
      return null;
    } finally {
      _submitting = false;
      notifyListeners();
    }
  }
}
