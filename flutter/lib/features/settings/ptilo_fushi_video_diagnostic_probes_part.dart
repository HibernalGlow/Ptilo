part of 'ptilo_fushi_video_diagnostic_panel.dart';

extension _PtiloFushiVideoDiagnosticProbes
    on _PtiloFushiVideoDiagnosticPanelState {
  Widget _buildProbesSection(
    BuildContext context,
    ReaderVideoController? controller,
  ) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final snap = controller?.snapshot;
    final hasDuration = snap != null && snap.duration > Duration.zero;
    final backTarget = controller?.fushiReturnTarget;
    final fwdTarget = controller?.fushiAdvanceTarget;
    final chapters = snap?.chapters ?? const <VideoChapter>[];
    final subTracks =
        controller?.transport?.subtitleTracks ?? const <VideoMediaTrack>[];
    final audioTracks =
        controller?.transport?.audioTracks ?? const <VideoMediaTrack>[];

    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Text(
          ptiloL10n(context, '播放控制与专项探针', 'Playback & Feature Probes'),
          style: tt.labelMedium?.copyWith(
            fontWeight: FontWeight.w700,
            color: scheme.onSurfaceVariant,
          ),
        ),
        const SizedBox(height: 8),
        Wrap(
          spacing: 8,
          runSpacing: 8,
          children: [
            FilledButton.tonalIcon(
              key: const ValueKey('fushi_diag_play_pause'),
              onPressed: controller == null
                  ? null
                  : () async {
                      await controller.togglePlay();
                      widget.onLog(
                        'Toggle play → ${controller.snapshot.playing ? 'playing' : 'paused'}',
                      );
                    },
              icon: Icon(
                snap?.playing == true
                    ? Icons.pause_rounded
                    : Icons.play_arrow_rounded,
                size: 16,
              ),
              label: Text(
                snap?.playing == true
                    ? ptiloL10n(context, '暂停', 'Pause')
                    : ptiloL10n(context, '播放', 'Play'),
              ),
            ),
            OutlinedButton(
              key: const ValueKey('fushi_diag_seek_back'),
              onPressed: controller == null
                  ? null
                  : () async {
                      await controller.seekBackward();
                      widget.onLog('Seek -10s');
                    },
              child: const Text('-10s'),
            ),
            OutlinedButton(
              key: const ValueKey('fushi_diag_seek_fwd'),
              onPressed: controller == null
                  ? null
                  : () async {
                      await controller.seekForward();
                      widget.onLog('Seek +10s');
                    },
              child: const Text('+10s'),
            ),
            OutlinedButton(
              key: const ValueKey('fushi_diag_step_back'),
              onPressed: controller == null
                  ? null
                  : () async {
                      await controller.stepFrame(-1);
                      widget.onLog('Step frame -1');
                    },
              child: Text(ptiloL10n(context, '上一帧', '-1F')),
            ),
            OutlinedButton(
              key: const ValueKey('fushi_diag_step_fwd'),
              onPressed: controller == null
                  ? null
                  : () async {
                      await controller.stepFrame(1);
                      widget.onLog('Step frame +1');
                    },
              child: Text(ptiloL10n(context, '下一帧', '+1F')),
            ),
            OutlinedButton(
              key: const ValueKey('fushi_diag_ab_loop'),
              onPressed: controller == null
                  ? null
                  : () {
                      controller.tapAbLoop();
                      widget.onLog(
                        controller.snapshot.abLoop != null
                            ? 'A-B loop active'
                            : (controller.markedPointA != null
                                  ? 'Marked point A'
                                  : 'Cleared A-B loop'),
                      );
                    },
              child: Text(
                snap?.abLoop != null
                    ? ptiloL10n(context, 'A-B 已激活', 'A-B Active')
                    : controller?.markedPointA != null
                    ? ptiloL10n(context, '标记 B 点', 'Set B')
                    : ptiloL10n(context, '标记 A 点', 'Set A'),
              ),
            ),
            if (snap?.abLoop != null || controller?.markedPointA != null)
              TextButton(
                key: const ValueKey('fushi_diag_ab_clear'),
                onPressed: controller == null
                    ? null
                    : () {
                        controller.clearAbLoop();
                        widget.onLog('Cleared A-B loop');
                      },
                child: Text(ptiloL10n(context, '清除 A-B', 'Clear A-B')),
              ),
            FilterChip(
              key: const ValueKey('fushi_diag_audio_only'),
              selected: snap?.audioOnly == true,
              label: Text(ptiloL10n(context, '仅音频', 'Audio Only')),
              onSelected: controller == null
                  ? null
                  : (v) async {
                      await controller.setAudioOnly(v);
                      widget.onLog('Audio-only → $v');
                    },
            ),
          ],
        ),
        const SizedBox(height: 10),
        Text(
          ptiloL10n(
            context,
            'Fushi 跳转历史、长按倍速与字幕同步探针',
            'Fushi Jump History, Hold-Speed & Subtitle Sync Probes',
          ),
          style: tt.labelSmall?.copyWith(
            fontWeight: FontWeight.w700,
            color: scheme.onSurfaceVariant,
          ),
        ),
        const SizedBox(height: 6),
        Wrap(
          spacing: 8,
          runSpacing: 8,
          children: [
            ActionChip(
              key: const ValueKey('fushi_diag_jump_25'),
              label: const Text('Jump 25%'),
              onPressed: controller == null || !hasDuration
                  ? null
                  : () async {
                      final target = snap.duration * 0.25;
                      await controller.jumpWithFushiHistory(target);
                      widget.onLog(
                        'Fushi jump → ${formatVideoTime(target)} (25%)',
                      );
                    },
            ),
            ActionChip(
              key: const ValueKey('fushi_diag_jump_75'),
              label: const Text('Jump 75%'),
              onPressed: controller == null || !hasDuration
                  ? null
                  : () async {
                      final target = snap.duration * 0.75;
                      await controller.jumpWithFushiHistory(target);
                      widget.onLog(
                        'Fushi jump → ${formatVideoTime(target)} (75%)',
                      );
                    },
            ),
            ActionChip(
              key: const ValueKey('fushi_diag_jump_back'),
              avatar: const Icon(Icons.undo_rounded, size: 16),
              label: Text(
                backTarget == null
                    ? ptiloL10n(context, '返回原位', 'Return')
                    : '${ptiloL10n(context, '返回', 'Back')} ${formatVideoTime(backTarget)}',
              ),
              onPressed: controller == null || !controller.canReturnFromFushiJump
                  ? null
                  : () async {
                      await controller.returnFromFushiJump();
                      widget.onLog('Fushi jump history return');
                    },
            ),
            ActionChip(
              key: const ValueKey('fushi_diag_jump_forward'),
              avatar: const Icon(Icons.redo_rounded, size: 16),
              label: Text(
                fwdTarget == null
                    ? ptiloL10n(context, '回到跳点', 'Forward')
                    : '${ptiloL10n(context, '前进', 'Fwd')} ${formatVideoTime(fwdTarget)}',
              ),
              onPressed:
                  controller == null || !controller.canAdvanceFushiJump
                  ? null
                  : () async {
                      await controller.advanceFushiJump();
                      widget.onLog('Fushi jump history forward');
                    },
            ),
            FilterChip(
              key: const ValueKey('fushi_diag_hold_speed_btn'),
              selected: controller?.isFushiHoldSpeedActive == true,
              label: Text(ptiloL10n(context, '模拟长按 2.0×', 'Hold 2.0× Probe')),
              onSelected: controller == null
                  ? null
                  : (_) => _toggleHoldSpeedProbe(controller),
            ),
          ],
        ),
        const SizedBox(height: 8),
        Wrap(
          spacing: 8,
          runSpacing: 8,
          children: [
            ActionChip(
              key: const ValueKey('fushi_diag_sub_delay_minus'),
              label: const Text('Sub -0.1s'),
              onPressed: controller == null
                  ? null
                  : () async {
                      await controller.nudgeSubtitleDelay(
                        const Duration(milliseconds: -100),
                      );
                      widget.onLog(
                        'Subtitle delay → ${controller.subtitleDelay.inMilliseconds}ms',
                      );
                    },
            ),
            ActionChip(
              key: const ValueKey('fushi_diag_sub_delay_reset'),
              label: const Text('Sub 0ms'),
              onPressed: controller == null
                  ? null
                  : () async {
                      await controller.setSubtitleDelay(Duration.zero);
                      widget.onLog('Subtitle delay reset → 0ms');
                    },
            ),
            ActionChip(
              key: const ValueKey('fushi_diag_sub_delay_plus'),
              label: const Text('Sub +0.1s'),
              onPressed: controller == null
                  ? null
                  : () async {
                      await controller.nudgeSubtitleDelay(
                        const Duration(milliseconds: 100),
                      );
                      widget.onLog(
                        'Subtitle delay → ${controller.subtitleDelay.inMilliseconds}ms',
                      );
                    },
            ),
            ActionChip(
              key: const ValueKey('fushi_diag_load_ext_sub'),
              avatar: const Icon(Icons.subtitles_rounded, size: 16),
              label: Text(ptiloL10n(context, '外挂字幕', 'Load Subtitle')),
              onPressed: controller == null
                  ? null
                  : () => _pickAndLoadSubtitle(controller),
            ),
            ChoiceChip(
              key: const ValueKey('fushi_diag_filter_neutral'),
              selected: _activeFilterPreset == 'neutral',
              label: Text(ptiloL10n(context, '滤镜:标准', 'Filter: Neutral')),
              onSelected: controller == null
                  ? null
                  : (_) => _applyFilterPreset(
                      controller,
                      'neutral',
                      VideoFilterState.neutral,
                    ),
            ),
            ChoiceChip(
              key: const ValueKey('fushi_diag_filter_contrast'),
              selected: _activeFilterPreset == 'contrast',
              label: Text(ptiloL10n(context, '滤镜:高对比', 'Filter: Contrast')),
              onSelected: controller == null
                  ? null
                  : (_) => _applyFilterPreset(
                      controller,
                      'contrast',
                      const VideoFilterState(
                        brightness: 104,
                        contrast: 122,
                        saturation: 112,
                      ),
                    ),
            ),
            ChoiceChip(
              key: const ValueKey('fushi_diag_filter_night'),
              selected: _activeFilterPreset == 'night',
              label: Text(ptiloL10n(context, '滤镜:夜间柔和', 'Filter: Night')),
              onSelected: controller == null
                  ? null
                  : (_) => _applyFilterPreset(
                      controller,
                      'night',
                      const VideoFilterState(
                        brightness: 88,
                        contrast: 94,
                        saturation: 90,
                      ),
                    ),
            ),
          ],
        ),
        if (chapters.isNotEmpty) ...[
          const SizedBox(height: 10),
          Text(
            ptiloL10n(context, '章节快速跳转', 'Chapter Quick Jump'),
            style: tt.labelSmall?.copyWith(
              fontWeight: FontWeight.w700,
              color: scheme.onSurfaceVariant,
            ),
          ),
          const SizedBox(height: 6),
          Wrap(
            spacing: 6,
            runSpacing: 6,
            children: [
              for (final ch in chapters)
                ActionChip(
                  key: ValueKey('fushi_diag_chapter_${ch.index}'),
                  label: Text('${formatVideoTime(ch.at)} ${ch.title}'),
                  onPressed: controller == null
                      ? null
                      : () async {
                          await controller.jumpToChapter(ch);
                          widget.onLog('Chapter jump → ${ch.title}');
                        },
                ),
            ],
          ),
        ],
        if (subTracks.isNotEmpty || audioTracks.isNotEmpty) ...[
          const SizedBox(height: 10),
          Wrap(
            spacing: 6,
            runSpacing: 6,
            children: [
              for (final st in subTracks)
                ChoiceChip(
                  key: ValueKey('fushi_diag_sub_track_${st.id}'),
                  selected: st.selected,
                  label: Text('Sub: ${st.title}'),
                  onSelected: controller == null
                      ? null
                      : (_) async {
                          await controller.selectSubtitleTrack(st.id);
                          widget.onLog('Selected subtitle track: ${st.title}');
                        },
                ),
              for (final at in audioTracks)
                ChoiceChip(
                  key: ValueKey('fushi_diag_audio_track_${at.id}'),
                  selected: at.selected,
                  label: Text('Audio: ${at.title}'),
                  onSelected: controller == null
                      ? null
                      : (_) async {
                          await controller.selectAudioTrack(at.id);
                          widget.onLog('Selected audio track: ${at.title}');
                        },
                ),
            ],
          ),
        ],
      ],
    );
  }

  Widget _buildMpvMatrixSection(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final store = widget.settingsStore;
    final profile = _prefs.fushiProfile;

    void toggleFlag(String key, bool next, String label) {
      store.setValue(key, next);
      widget.onLog('MPV flag $label → $next');
    }

    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Text(
          ptiloL10n(
            context,
            'Fushi MPV 内核特性矩阵与续播策略',
            'Fushi MPV Kernel Matrix & Resume Policy',
          ),
          style: tt.labelMedium?.copyWith(
            fontWeight: FontWeight.w700,
            color: scheme.onSurfaceVariant,
          ),
        ),
        const SizedBox(height: 8),
        Wrap(
          key: const ValueKey('fushi_diag_mpv_matrix'),
          spacing: 8,
          runSpacing: 8,
          children: [
            FilterChip(
              key: const ValueKey('fushi_diag_chip_hwdec'),
              selected: profile.hardwareDecode,
              label: const Text('hwdec'),
              onSelected: (v) => toggleFlag(
                PtiloMediaPreferences.hardwareDecodeKey,
                v,
                'hwdec',
              ),
            ),
            FilterChip(
              key: const ValueKey('fushi_diag_chip_deinterlace'),
              selected: profile.deinterlace,
              label: const Text('deinterlace'),
              onSelected: (v) => toggleFlag(
                PtiloMediaPreferences.deinterlaceKey,
                v,
                'deinterlace',
              ),
            ),
            FilterChip(
              key: const ValueKey('fushi_diag_chip_pitch'),
              selected: profile.audioPitchCorrection,
              label: const Text('audio-pitch'),
              onSelected: (v) => toggleFlag(
                PtiloMediaPreferences.audioPitchCorrectionKey,
                v,
                'audio-pitch',
              ),
            ),
            FilterChip(
              key: const ValueKey('fushi_diag_chip_deband'),
              selected: profile.deband,
              label: const Text('deband'),
              onSelected: (v) =>
                  toggleFlag(PtiloMediaPreferences.debandKey, v, 'deband'),
            ),
            FilterChip(
              key: const ValueKey('fushi_diag_chip_dither'),
              selected: profile.dither,
              label: const Text('dither'),
              onSelected: (v) =>
                  toggleFlag(PtiloMediaPreferences.ditherKey, v, 'dither'),
            ),
            FilterChip(
              key: const ValueKey('fushi_diag_chip_audio_recovery'),
              selected: profile.enableAudioRecovery,
              label: const Text('audio-recovery'),
              onSelected: (v) => toggleFlag(
                PtiloMediaPreferences.enableAudioRecoveryKey,
                v,
                'audio-recovery',
              ),
            ),
            FilterChip(
              key: const ValueKey('fushi_diag_chip_playable_end'),
              selected: profile.enablePlayableEndFix,
              label: const Text('playable-end-fix'),
              onSelected: (v) => toggleFlag(
                PtiloMediaPreferences.enablePlayableEndFixKey,
                v,
                'playable-end-fix',
              ),
            ),
            FilterChip(
              key: const ValueKey('fushi_diag_chip_autoplay'),
              selected: _prefs.autoplay,
              label: Text(ptiloL10n(context, '自动播放', 'autoplay')),
              onSelected: (v) =>
                  toggleFlag(PtiloMediaPreferences.autoplayKey, v, 'autoplay'),
            ),
            FilterChip(
              key: const ValueKey('fushi_diag_chip_pinned'),
              selected: _prefs.controlsPinned,
              label: Text(ptiloL10n(context, '常驻控制栏', 'pin-controls')),
              onSelected: (v) => toggleFlag(
                PtiloMediaPreferences.controlsPinnedKey,
                v,
                'pin-controls',
              ),
            ),
          ],
        ),
        const SizedBox(height: 10),
        PtiloConnectedPillGroup<MediaResumeMode>(
          keyPrefix: 'fushi_diag_resume_mode',
          selectedValue: _prefs.resumeMode,
          onSelected: (mode) {
            store.setValue(PtiloMediaPreferences.resumeModeKey, mode.name);
            widget.onLog('Resume policy → ${mode.name}');
          },
          options: [
            (
              value: MediaResumeMode.off,
              label: ptiloL10n(context, '不续播', 'Resume Off'),
              icon: null,
            ),
            (
              value: MediaResumeMode.longVideos,
              label: ptiloL10n(context, '长视频续播 (≥10m)', 'Long (≥10m)'),
              icon: null,
            ),
            (
              value: MediaResumeMode.all,
              label: ptiloL10n(context, '全部续播', 'Resume All'),
              icon: null,
            ),
          ],
        ),
      ],
    );
  }

  Widget _buildLogSection(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Row(
          children: [
            Expanded(
              child: Text(
                ptiloL10n(context, '诊断事件日志', 'Diagnostic Event Log'),
                style: tt.labelMedium?.copyWith(
                  fontWeight: FontWeight.w700,
                  color: scheme.onSurfaceVariant,
                ),
              ),
            ),
            if (widget.logs.isNotEmpty)
              TextButton(
                key: const ValueKey('fushi_diag_clear_log'),
                onPressed: widget.onClearLogs,
                child: Text(ptiloL10n(context, '清空日志', 'Clear')),
              ),
          ],
        ),
        const SizedBox(height: 6),
        Container(
          key: const ValueKey('fushi_diag_log_box'),
          width: double.infinity,
          padding: const EdgeInsets.all(10),
          decoration: BoxDecoration(
            color: scheme.surfaceContainerHighest.withValues(alpha: 0.6),
            borderRadius: BorderRadius.circular(14),
          ),
          child: widget.logs.isEmpty
              ? Text(
                  ptiloL10n(
                    context,
                    '暂无诊断事件，操作播放器或上方探针将实时记录',
                    'No diagnostic events yet. Interact with the player or probes above.',
                  ),
                  style: tt.bodySmall?.copyWith(
                    color: scheme.onSurfaceVariant,
                  ),
                )
              : Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    for (final line in widget.logs.take(12))
                      Padding(
                        padding: const EdgeInsets.symmetric(vertical: 1.5),
                        child: Text(
                          line,
                          style: tt.bodySmall?.copyWith(
                            fontFamily: 'monospace',
                            fontSize: 11.5,
                          ),
                        ),
                      ),
                  ],
                ),
        ),
      ],
    );
  }
}
