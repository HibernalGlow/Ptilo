import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/core/ptilo_async_image.dart';

/// 多站点适配回归：外部来源图片不得经 Kotlin 缓存代理借用 Pixiv Referer（审计第 17 项）。
void main() {
  group('shouldUseKotlinImageCache 仅放行 Pixiv 图床', () {
    test('pximg.net 及其子域走 Kotlin 代理', () {
      expect(
        PtiloAsyncImage.shouldUseKotlinImageCache(
          'https://i.pximg.net/img-original/img/1.png',
        ),
        isTrue,
      );
      expect(
        PtiloAsyncImage.shouldUseKotlinImageCache('https://pximg.net/a.jpg'),
        isTrue,
      );
    });

    test('外部来源图片不走 Kotlin 代理', () {
      for (final url in const [
        'https://cdn.donmai.us/original/aa/bb/x.jpg',
        'https://img3.gelbooru.com/images/aa/bb/x.png',
        'https://files.yande.re/image/x.jpg',
        'https://static1.e621.net/data/aa/bb/x.png',
        'https://n1.kemono.cr/data/a.jpg',
        'https://pawchive.pw/a.jpg',
      ]) {
        expect(
          PtiloAsyncImage.shouldUseKotlinImageCache(url),
          isFalse,
          reason: url,
        );
      }
    });

    test('伪装成 pximg 的主机不放行', () {
      expect(
        PtiloAsyncImage.shouldUseKotlinImageCache(
          'https://pximg.net.evil.example/a.jpg',
        ),
        isFalse,
      );
      expect(
        PtiloAsyncImage.shouldUseKotlinImageCache('https://notpximg.net/a.jpg'),
        isFalse,
      );
    });

    test('带自定义请求头或非远端地址时不走代理', () {
      expect(
        PtiloAsyncImage.shouldUseKotlinImageCache(
          'https://i.pximg.net/a.png',
          headers: const {'Referer': 'https://example.com/'},
        ),
        isFalse,
      );
      expect(
        PtiloAsyncImage.shouldUseKotlinImageCache('/tmp/local.png'),
        isFalse,
      );
    });
  });

  group('effectiveNetworkHeadersFor 不向外部来源回落 Pixiv 头', () {
    test('Pixiv 图床使用 Pixiv 头', () {
      expect(
        PtiloAsyncImage.effectiveNetworkHeadersFor('https://i.pximg.net/a.png'),
        PtiloAsyncImage.pixivHeaders,
      );
    });

    test('Pawchive 使用自身头', () {
      expect(
        PtiloAsyncImage.effectiveNetworkHeadersFor('https://pawchive.pw/a.jpg'),
        PtiloAsyncImage.pawchiveHeaders,
      );
    });

    test('未声明头的外部来源返回空头', () {
      expect(
        PtiloAsyncImage.effectiveNetworkHeadersFor(
          'https://cdn.donmai.us/original/x.jpg',
        ),
        isEmpty,
      );
    });

    test('调用方声明的头优先', () {
      const custom = {'Referer': 'https://danbooru.donmai.us/'};
      expect(
        PtiloAsyncImage.effectiveNetworkHeadersFor(
          'https://i.pximg.net/a.png',
          headers: custom,
        ),
        custom,
      );
    });
  });
}
