import 'package:flutter_test/flutter_test.dart';
import 'package:pindl/core/utils/pin_url_validator.dart';

void main() {
  test('login-wall redirect is unwrapped to the pin in `next`', () {
    const raw = 'https://www.pinterest.com/login/'
        '?next=%2Fpin%2F811210951663904097%2Fsent%2F%3Finvite_code%3D586d3a955ac8431386e9133e85390af7'
        '%26sender%3D877498446054185742%26sfo%3D1&auth_gate=1&gate_ref=direct';
    final r = PinUrlValidator.cleanRedirectedUrl(raw);
    expect(r, isNotNull);
    expect(r!.type, 'pin');
    expect(r.pinId, '811210951663904097');
  });

  test('login URL without a usable `next` is not mistaken for a username', () {
    expect(
        PinUrlValidator.cleanRedirectedUrl('https://www.pinterest.com/login/'),
        isNull);
  });
}
