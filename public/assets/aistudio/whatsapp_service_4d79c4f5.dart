import 'package:flutter/foundation.dart';
import 'package:flutter/services.dart';
import 'package:url_launcher/url_launcher.dart';

class WhatsAppService {
  static const _channel = MethodChannel('getraenke_zustellung/whatsapp');

  static Future<bool> open() async {
    try {
      if (!kIsWeb && defaultTargetPlatform == TargetPlatform.android) {
        return await _channel.invokeMethod<bool>('open') ?? false;
      }
      if (!kIsWeb && defaultTargetPlatform == TargetPlatform.iOS) {
        return await launchUrl(Uri.parse('whatsapp://app'),
            mode: LaunchMode.externalApplication);
      }
      return false;
    } on PlatformException catch (error) {
      debugPrint('WhatsApp konnte nicht geöffnet werden: $error');
      return false;
    } on MissingPluginException catch (error) {
      debugPrint('WhatsApp-Integration nicht verfügbar: $error');
      return false;
    }
  }
}
