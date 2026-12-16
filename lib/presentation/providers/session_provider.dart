import 'dart:io' show Platform;

import 'package:flutter/foundation.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:shared_preferences/shared_preferences.dart';

import '../../core/constants/pinterest_constants.dart';
import 'theme_provider.dart' show sharedPreferencesProvider;

/// The user's Pinterest login (cookie string captured by the in-app login).
class PinSession {
  final String? cookie;
  const PinSession({this.cookie});

  bool get isLoggedIn => cookie != null && cookie!.isNotEmpty;
}

/// Opens the native WebView login and stores the resulting session cookie.
class PinSessionNotifier extends StateNotifier<PinSession> {
  PinSessionNotifier(this._prefs)
      : super(PinSession(cookie: _prefs?.getString(_prefKey)));

  static const _prefKey = 'pinterest_session_cookie';
  static const _channel = MethodChannel('com.motebaya.pindl/login');

  final SharedPreferences? _prefs;

  /// Show the login page. Returns true when the user logged in.
  Future<bool> login() async {
    if (!Platform.isAndroid) return false;
    try {
      final cookie = await _channel.invokeMethod<String>(
        'openLogin',
        {'userAgent': PinterestConstants.userAgent},
      );
      if (cookie == null || cookie.isEmpty) return false; // cancelled
      await _prefs?.setString(_prefKey, cookie);
      state = PinSession(cookie: cookie);
      return true;
    } on PlatformException catch (e) {
      debugPrint('Pinterest login failed: $e');
      return false;
    }
  }

  Future<void> logout() async {
    try {
      if (Platform.isAndroid) await _channel.invokeMethod('clearLogin');
    } on PlatformException catch (e) {
      debugPrint('Clearing login cookies failed: $e');
    }
    await _prefs?.remove(_prefKey);
    state = const PinSession();
  }
}

final pinSessionProvider =
    StateNotifierProvider<PinSessionNotifier, PinSession>((ref) {
  return PinSessionNotifier(ref.watch(sharedPreferencesProvider));
});
