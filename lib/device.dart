import 'dart:async';

import 'package:flutter/foundation.dart';
import 'package:flutter/services.dart';

/// What the phone currently allows.
class Status {
  const Status({this.microphone = false, this.accessibility = false, this.running = false, this.battery = false});

  final bool microphone;

  /// Switched on in Android's settings.
  final bool accessibility;

  /// Android has actually started it. Some phones leave it switched on but stopped.
  final bool running;
  final bool battery;

  bool get ready => microphone && accessibility && running;
}

class Prefs {
  Prefs(Map<Object?, Object?> m)
    : enabled = m['enabled']! as bool,
      removeFillers = m['removeFillers']! as bool,
      livePreview = m['livePreview']! as bool,
      haptics = m['haptics']! as bool,
      keepHistory = m['keepHistory']! as bool,
      setupDone = m['setupDone']! as bool,
      bubbleScale = m['bubbleScale']! as double,
      version = m['version']! as String,
      languages = (m['languages']! as List).cast<String>(),
      words = (m['words']! as List).cast<String>();

  final bool enabled, removeFillers, livePreview, haptics, keepHistory, setupDone;
  final double bubbleScale;
  final String version;
  final List<String> languages, words;
}

class Dictation {
  Dictation(Map<Object?, Object?> m)
    : id = m['id']! as int,
      text = m['text']! as String,
      app = m['app']! as String;

  final int id;
  final String text, app;

  DateTime get at => DateTime.fromMillisecondsSinceEpoch(id);
}

class Language {
  Language(Map<Object?, Object?> m) : code = m['code']! as String, name = m['name']! as String, native = m['native']! as String;

  final String code, name, native;
}

class Pack {
  Pack(Map<Object?, Object?> m)
    : id = m['id']! as String,
      bytes = m['bytes']! as int,
      bundled = m['bundled']! as bool,
      installed = m['installed']! as bool,
      got = m['got'] as int?,
      languages = [for (final l in m['languages']! as List) Language(l as Map<Object?, Object?>)];

  final String id;
  final int bytes;
  final bool bundled, installed;

  /// Bytes downloaded so far, while a download runs.
  final int? got;
  final List<Language> languages;
}

/// The Android side: the bubble, the speech engine and what they remember. Everything the screens show comes from
/// here, and changes there show up here by themselves.
class Device extends ChangeNotifier {
  static const _calls = MethodChannel('keyless');
  static const _events = EventChannel('keyless/events');

  Status status = const Status();
  Prefs? prefs;
  List<Dictation> history = const [];
  List<Pack> packs = const [];

  /// Things to tell the person once, such as a failed download.
  final _messages = StreamController<String>.broadcast();
  Stream<String> get messages => _messages.stream;

  StreamSubscription<dynamic>? _sub;

  Future<void> start() async {
    _sub = _events.receiveBroadcastStream().listen((e) {
      final m = e as Map<Object?, Object?>;
      switch (m['what']) {
        case 'settings':
          _loadPrefs();
        case 'history':
          _loadHistory();
        case 'packs':
          _loadPacks();
          if (m['value'] case final String error) _messages.add(error);
        case 'service':
          refresh();
      }
    });
    await Future.wait([refresh(), _loadPrefs(), _loadHistory(), _loadPacks()]);
  }

  @override
  void dispose() {
    _sub?.cancel();
    _messages.close();
    super.dispose();
  }

  /// Permissions change behind the app's back, in Android's settings.
  Future<void> refresh() async {
    final m = (await _calls.invokeMapMethod<String, bool>('status'))!;
    status = Status(microphone: m['microphone']!, accessibility: m['accessibility']!, running: m['running']!, battery: m['battery']!);
    notifyListeners();
  }

  Future<void> _loadPrefs() async {
    prefs = Prefs((await _calls.invokeMapMethod<Object?, Object?>('settings'))!);
    notifyListeners();
  }

  Future<void> _loadHistory() async {
    history = [for (final m in (await _calls.invokeListMethod<Object?>('history'))!) Dictation(m! as Map<Object?, Object?>)];
    notifyListeners();
  }

  Future<void> _loadPacks() async {
    packs = [for (final m in (await _calls.invokeListMethod<Object?>('packs'))!) Pack(m! as Map<Object?, Object?>)];
    notifyListeners();
  }

  Future<void> set(String key, Object value) => _calls.invokeMethod('set', {'key': key, 'value': value});
  Future<void> removeHistory(int id) => _calls.invokeMethod('removeHistory', id);
  Future<void> clearHistory() => _calls.invokeMethod('clearHistory');
  Future<void> download(Pack p) => _calls.invokeMethod('download', p.id);
  Future<void> stopDownload(Pack p) => _calls.invokeMethod('stopDownload', p.id);
  Future<void> removePack(Pack p) => _calls.invokeMethod('removePack', p.id);
  Future<void> openAccessibility() => _calls.invokeMethod('openAccessibility');
  Future<void> openAppInfo() => _calls.invokeMethod('openAppInfo');
  Future<void> openPrivacy() => _calls.invokeMethod('openPrivacy');
  Future<void> openBattery() => _calls.invokeMethod('openBattery');
  Future<void> askMicrophone() async {
    await _calls.invokeMethod<bool>('askMicrophone');
    await refresh();
  }

  /// The names of the chosen languages.
  String get languageNames {
    final chosen = prefs?.languages ?? const [];
    final names = {for (final p in packs) for (final l in p.languages) l.code: l.name};
    return chosen.map((c) => names[c] ?? c).join(', ');
  }
}
