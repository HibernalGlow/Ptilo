import 'dart:io';

import 'package:flutter/material.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';

import 'package:ptilo_flutter/core/ptilo_async_image.dart';

/// 下载任务缩略图：本地文件 → 目录内首张图 → 网络预览（mediaUrl）→ 占位。
///
/// 不依赖任务状态：只要本地产物存在就显示，避免状态滞后（如 QUEUED 残留）导致不出图。
class PtiloDownloadThumbnail extends StatefulWidget {
  const PtiloDownloadThumbnail({
    super.key,
    required this.task,
    required this.client,
    required this.placeholder,
    this.cacheWidth = 240,
    this.fit = BoxFit.cover,
    this.onImageSize,
  });

  final PtiloDownloadTaskSummary task;
  final PtiloCoreClient? client;
  final Widget placeholder;
  final int cacheWidth;
  final BoxFit fit;
  final ValueChanged<Size>? onImageSize;

  static const _imageExts = {'png', 'jpg', 'jpeg', 'webp', 'gif', 'bmp'};

  static bool isImagePath(String path) {
    final dot = path.lastIndexOf('.');
    if (dot < 0 || dot == path.length - 1) return false;
    return _imageExts.contains(path.substring(dot + 1).toLowerCase());
  }

  /// 解析可显示的本地图片；目录取排序后第一张图片。
  static Future<File?> resolveLocalImage(String rawPath) async {
    final path = rawPath.trim();
    if (path.isEmpty) return null;
    try {
      final file = File(path);
      if (await file.exists()) return isImagePath(path) ? file : null;
      final dir = Directory(path);
      if (!await dir.exists()) return null;
      final images = <File>[];
      await for (final entity in dir.list(followLinks: false)) {
        if (entity is File && isImagePath(entity.path)) images.add(entity);
      }
      if (images.isEmpty) return null;
      images.sort((a, b) => a.path.compareTo(b.path));
      return images.first;
    } catch (_) {
      return null;
    }
  }

  @override
  State<PtiloDownloadThumbnail> createState() => _PtiloDownloadThumbnailState();
}

class _PtiloDownloadThumbnailState extends State<PtiloDownloadThumbnail> {
  late Future<File?> _local;
  ImageStream? _stream;
  ImageStreamListener? _listener;
  ImageProvider? _observed;

  // 与 Image 共用同一次解码，首帧到达后把真实宽高交给瀑布流。
  void _observeSize(ImageProvider provider) {
    if (_observed == provider || widget.onImageSize == null) return;
    _detach();
    _observed = provider;
    _stream = provider.resolve(ImageConfiguration.empty);
    _listener = ImageStreamListener((info, _) {
      final image = info.image;
      final size = Size(image.width.toDouble(), image.height.toDouble());
      info.dispose();
      _detach();
      if (mounted) widget.onImageSize?.call(size);
    }, onError: (_, _) => _detach());
    _stream!.addListener(_listener!);
  }

  void _detach() {
    if (_listener != null) _stream?.removeListener(_listener!);
    _listener = null;
    _stream = null;
  }

  @override
  void dispose() {
    _detach();
    super.dispose();
  }

  @override
  void initState() {
    super.initState();
    _local = PtiloDownloadThumbnail.resolveLocalImage(widget.task.outputPath);
  }

  @override
  void didUpdateWidget(PtiloDownloadThumbnail old) {
    super.didUpdateWidget(old);
    if (old.task.outputPath != widget.task.outputPath ||
        old.task.status != widget.task.status) {
      _detach();
      _observed = null;
      _local = PtiloDownloadThumbnail.resolveLocalImage(widget.task.outputPath);
    }
  }

  Widget _network() {
    final url = widget.task.mediaUrl.trim();
    if (url.isEmpty || !url.startsWith('http')) return widget.placeholder;
    return PtiloAsyncImage(
      url: url,
      client: widget.client,
      fit: widget.fit,
      onImageSize: widget.onImageSize,
      isThumbnail: true,
      fallbackIcon: Icons.image_outlined,
    );
  }

  @override
  Widget build(BuildContext context) {
    return FutureBuilder<File?>(
      future: _local,
      builder: (context, snap) {
        final file = snap.data;
        if (file != null) {
          final provider = ResizeImage.resizeIfNeeded(
            widget.cacheWidth,
            null,
            FileImage(file),
          );
          _observeSize(provider);
          return Image(
            image: provider,
            fit: widget.fit,
            gaplessPlayback: true,
            errorBuilder: (_, _, _) => _network(),
          );
        }
        if (snap.connectionState != ConnectionState.done) {
          return widget.placeholder;
        }
        return _network();
      },
    );
  }
}
