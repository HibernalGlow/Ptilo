part of 'ptilo_x_page.dart';

extension _PtiloXRevoke on _PtiloXPageState {
  Future<void> _revokeSession() async {
    if (_busy) return;
    final s = xStrings(context);
    var removeRemote = false;
    final confirmed = await showDialog<bool>(
      context: context,
      builder: (dialogCtx) => StatefulBuilder(
        builder: (dialogCtx, setDialogState) => AlertDialog(
          title: Text(s.revokeConfirmTitle),
          content: Column(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(s.revokeConfirmBody),
              const SizedBox(height: 8),
              CheckboxListTile(
                contentPadding: EdgeInsets.zero,
                value: removeRemote,
                onChanged: (v) =>
                    setDialogState(() => removeRemote = v == true),
                title: Text(s.revokeAlsoRemote),
              ),
            ],
          ),
          actions: [
            TextButton(
              onPressed: () => Navigator.pop(dialogCtx, false),
              child: Text(
                MaterialLocalizations.of(dialogCtx).cancelButtonLabel,
              ),
            ),
            FilledButton(
              onPressed: () => Navigator.pop(dialogCtx, true),
              child: Text(s.revokeButton),
            ),
          ],
        ),
      ),
    );
    if (!mounted || confirmed != true) return;
    // ignore: invalid_use_of_protected_member
    setState(() {
      _busy = true;
      _errorCode = null;
      _notice = null;
    });
    try {
      await _x.revoke(removeRemote: removeRemote);
      await _refreshSessionStatus();
      if (!mounted) return;
      // ignore: invalid_use_of_protected_member
      setState(() {
        _items = const [];
        _nextCursor = null;
        _profileItems = const [];
        _profileCursor = null;
        _profileLoaded = false;
        _feedItems.clear();
        _feedCursors.clear();
        _feedBatchMs.clear();
        _likedOverrides.clear();
        _followedOverrides.clear();
        _retweetedOverrides.clear();
        _bookmarkedOverrides.clear();
        _homeTabsPresenter.clearAll();
        _works = const [];
        _activeWorkId = null;
        _notice = s.revokeSuccess;
      });
    } catch (e) {
      await _recordError(e);
    } finally {
      // ignore: invalid_use_of_protected_member
      if (mounted) setState(() => _busy = false);
    }
  }
}
