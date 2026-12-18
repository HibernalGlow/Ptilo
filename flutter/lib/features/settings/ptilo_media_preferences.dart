import 'package:flutter/material.dart';
import 'package:venire_media_player/venire_media_player.dart';

import 'ptilo_settings_store.dart';

class PtiloMediaPreferences {
  const PtiloMediaPreferences(this.store);

  static const backendKey = 'media.playerBackend';
  static const hardwareDecodeKey = 'media.hardwareDecode';
  static const deinterlaceKey = 'media.deinterlace';
  static const autoplayKey = 'media.autoplay';
  static const controlsPinnedKey = 'media.controlsPinned';
  static const fitKey = 'media.videoFit';
  static const audioPitchCorrectionKey = 'media.fushiAudioPitchCorrection';
  static const debandKey = 'media.fushiDeband';
  static const ditherKey = 'media.fushiDither';
  static const enableAudioRecoveryKey = 'media.fushiEnableAudioRecovery';
  static const enablePlayableEndFixKey = 'media.fushiEnablePlayableEndFix';
  static const resumeModeKey = 'media.fushiResumeMode';

  final PtiloSettingsStore? store;

  MediaPlayerBackendKind get backend => MediaPlayerBackendKind.parse(
    store?.stringValue(backendKey, MediaPlayerBackendKind.rossi.name),
  );
  bool get hardwareDecode => store?.boolValue(hardwareDecodeKey, true) ?? true;
  bool get deinterlace => store?.boolValue(deinterlaceKey, false) ?? false;
  bool get autoplay => store?.boolValue(autoplayKey, true) ?? true;
  bool get controlsPinned =>
      store?.boolValue(controlsPinnedKey, false) ?? false;
  bool get audioPitchCorrection =>
      store?.boolValue(audioPitchCorrectionKey, true) ?? true;
  bool get deband => store?.boolValue(debandKey, false) ?? false;
  bool get dither => store?.boolValue(ditherKey, false) ?? false;
  bool get enableAudioRecovery =>
      store?.boolValue(enableAudioRecoveryKey, true) ?? true;
  bool get enablePlayableEndFix =>
      store?.boolValue(enablePlayableEndFixKey, true) ?? true;

  MediaResumeMode get resumeMode => switch (store?.stringValue(
    resumeModeKey,
    MediaResumeMode.all.name,
  )) {
    'off' => MediaResumeMode.off,
    'longVideos' => MediaResumeMode.longVideos,
    _ => MediaResumeMode.all,
  };

  FushiMpvProfile get fushiProfile => FushiMpvProfile(
    hardwareDecode: hardwareDecode,
    deinterlace: deinterlace,
    audioPitchCorrection: audioPitchCorrection,
    deband: deband,
    dither: dither,
    enableAudioRecovery: enableAudioRecovery,
    enablePlayableEndFix: enablePlayableEndFix,
  );

  String get fitName => store?.stringValue(fitKey, 'contain') ?? 'contain';
  BoxFit get fit => switch (fitName) {
    'cover' => BoxFit.cover,
    'fill' => BoxFit.fill,
    _ => BoxFit.contain,
  };

  VideoPageSettings settings(
    BuildContext context, {
    MediaPlayerBackendKind? sessionBackend,
  }) => VideoPageSettings(
    autoplay: autoplay,
    controlsPinned: controlsPinned,
    hardwareDecode: hardwareDecode,
    deinterlace: deinterlace,
    reduceMotion:
        (store?.boolValue('appearance.reducedMotion', false) ?? false) ||
        MediaQuery.disableAnimationsOf(context),
    playerBackend: sessionBackend ?? backend,
    fushiProfile: fushiProfile,
    resumeMode: resumeMode,
  );
}
