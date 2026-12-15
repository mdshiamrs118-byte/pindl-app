import 'dart:io' show Platform;

import 'package:flutter/foundation.dart';
import 'package:flutter/services.dart';

/// Pulls a Pinterest link out of text received from the Android share sheet.
///
/// Pinterest shares look like `https://pin.it/AbC123` or
/// `https://www.pinterest.com/pin/1234567890123456/`, sometimes wrapped in
/// extra words ("Check out this Pin! https://pin.it/AbC123"), so the first
/// matching URL in the text is used.
class SharedLinkParser {
  SharedLinkParser._();

  static final RegExp _urlPattern = RegExp(
    r'https?:\/\/(?:[\w-]+\.)*(?:pinterest\.[a-z.]+|pin\.it)\/[^\s<>"]*',
    caseSensitive: false,
  );

  /// Returns the first Pinterest / pin.it URL in [text], or null.
  static String? extractPinterestUrl(String text) {
    final match = _urlPattern.firstMatch(text);
    if (match == null) return null;
    // Trailing punctuation from prose ("...pin.it/abc.") is not part of the URL.
    return match.group(0)!.replaceAll(RegExp(r'[.,;:!?)\]]+$'), '');
  }
}

/// Bridge to the native share-sheet channel (see MainActivity.kt).
class ShareIntentService {
  ShareIntentService._();

  static const MethodChannel _channel = MethodChannel('com.motebaya.pindl/share');

  /// Text that launched the app from the share sheet (cold start), or null.
  /// Native clears it after the first read, so it is delivered once.
  static Future<String?> getInitialSharedText() async {
    if (!Platform.isAndroid) return null;
    try {
      return await _channel.invokeMethod<String>('getInitialSharedText');
    } on PlatformException catch (e) {
      debugPrint('getInitialSharedText failed: $e');
    } on MissingPluginException {
      // Host without the channel (tests, other platforms).
    }
    return null;
  }

  /// Listen for shares that arrive while the app is already running.
  static void setOnSharedText(void Function(String text) onText) {
    if (!Platform.isAndroid) return;
    _channel.setMethodCallHandler((call) async {
      if (call.method == 'onSharedText') {
        final text = call.arguments as String?;
        if (text != null && text.isNotEmpty) onText(text);
      }
    });
  }

  static void clearOnSharedText() {
    if (!Platform.isAndroid) return;
    _channel.setMethodCallHandler(null);
  }
}
