import 'package:flutter_test/flutter_test.dart';
import 'package:pindl/core/platform/share_intent_service.dart';
import 'package:pindl/core/utils/pin_url_validator.dart';

void main() {
  loginWallTests();
  group('SharedLinkParser.extractPinterestUrl', () {
    test('bare pin.it short link', () {
      expect(SharedLinkParser.extractPinterestUrl('https://pin.it/AbC123'),
          'https://pin.it/AbC123');
    });

    test('long pin URL', () {
      const url = 'https://www.pinterest.com/pin/1234567890123456/';
      expect(SharedLinkParser.extractPinterestUrl(url), url);
    });

    test('regional subdomain', () {
      const url = 'https://id.pinterest.com/pin/1234567890123456/';
      expect(SharedLinkParser.extractPinterestUrl(url), url);
    });

    test('link wrapped in share-sheet prose', () {
      expect(
        SharedLinkParser.extractPinterestUrl(
            'Check out this Pin! https://pin.it/AbC123 via Pinterest'),
        'https://pin.it/AbC123',
      );
    });

    test('trailing sentence punctuation is dropped', () {
      expect(SharedLinkParser.extractPinterestUrl('see https://pin.it/AbC123.'),
          'https://pin.it/AbC123');
    });

    test('non-Pinterest text yields null', () {
      expect(SharedLinkParser.extractPinterestUrl('https://example.com/pin/1'),
          isNull);
      expect(SharedLinkParser.extractPinterestUrl('hello'), isNull);
    });

    test('extracted pin links pass the app validator', () {
      for (final text in [
        'https://pin.it/AbC123',
        'Look! https://www.pinterest.com/pin/1234567890123456/',
      ]) {
        final url = SharedLinkParser.extractPinterestUrl(text)!;
        expect(PinUrlValidator.detectInputType(url), 'pin');
      }
    });
  });
}

void loginWallTests() {
  group('cleanRedirectedUrl login wall', () {
    test('unwraps pin from /login/?next=', () {
      final r = PinUrlValidator.cleanRedirectedUrl(
          'https://www.pinterest.com/login/?next=%2Fpin%2F811210951663904097%2Fsent%2F%3Finvite_code%3Dabc%26sfo%3D1&auth_gate=1&gate_ref=direct');
      expect(r?.type, 'pin');
      expect(r?.pinId, '811210951663904097');
    });

    test('login without next is not a username', () {
      expect(
          PinUrlValidator.cleanRedirectedUrl('https://www.pinterest.com/login/'),
          isNull);
    });
  });
}
