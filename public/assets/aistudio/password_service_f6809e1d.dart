import 'dart:convert';
import 'dart:isolate';
import 'dart:math';
import 'dart:typed_data';
import 'package:crypto/crypto.dart';

class PasswordCredentials {
  final String salt;
  final String hash;

  const PasswordCredentials(this.salt, this.hash);
}

class PasswordService {
  static const minimumLength = 8;
  static const _iterations = 600000;
  static const _saltLength = 16;

  static Future<PasswordCredentials> hashPassword(String password) async {
    final random = Random.secure();
    final salt = List<int>.generate(_saltLength, (_) => random.nextInt(256));
    final hash = await Isolate.run(
        () => _deriveKey(utf8.encode(password), salt, _iterations));
    return PasswordCredentials(base64UrlEncode(salt), base64UrlEncode(hash));
  }

  static Future<bool> verifyPassword(
      String password, PasswordCredentials credentials) async {
    late final List<int> salt;
    late final List<int> expected;
    try {
      salt = base64Url.decode(credentials.salt);
      expected = base64Url.decode(credentials.hash);
    } on FormatException {
      throw const FormatException('Zugangsdaten sind beschädigt.');
    }
    if (salt.length != _saltLength || expected.length != 32) {
      throw const FormatException('Zugangsdaten sind beschädigt.');
    }
    final actual = await Isolate.run(
        () => _deriveKey(utf8.encode(password), salt, _iterations));
    var difference = 0;
    for (var i = 0; i < expected.length; i++) {
      difference |= expected[i] ^ actual[i];
    }
    return difference == 0;
  }
}

Uint8List _deriveKey(List<int> password, List<int> salt, int iterations) {
  final mac = Hmac(sha256, password);
  final block = Uint8List(salt.length + 4)
    ..setRange(0, salt.length, salt)
    ..[salt.length + 3] = 1;
  var current = mac.convert(block).bytes;
  final result = Uint8List.fromList(current);
  for (var i = 1; i < iterations; i++) {
    current = mac.convert(current).bytes;
    for (var j = 0; j < result.length; j++) {
      result[j] ^= current[j];
    }
  }
  return result;
}
