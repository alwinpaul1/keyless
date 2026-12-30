import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:keyless/device.dart';
import 'package:keyless/main.dart';
import 'package:material_ui/material_ui.dart';

/// The Android side, played by a few maps.
class FakePhone {
  final status = {'microphone': true, 'accessibility': true, 'running': true, 'battery': false};
  final settings = <String, Object>{
    'enabled': true, 'removeFillers': true, 'livePreview': true, 'haptics': true, 'keepHistory': true, 'setupDone': true, //
    'bubbleScale': 1.0, 'version': '1.0.0', 'languages': ['en'], 'words': <String>[],
  };
  List<Map<String, Object?>> history = [];
  final calls = <String>[];

  Map<String, Object?> pack(String id, List<(String, String)> languages, {bool installed = false}) => {
    'id': id, 'bytes': 32000000, 'bundled': id == 'en', 'installed': installed, 'got': null, //
    'languages': [for (final (c, n) in languages) {'code': c, 'name': n, 'native': n}],
  };

  late final packs = [
    pack('en', [('en', 'English')], installed: true),
    pack('hi', [('hi', 'Hindi'), ('mr', 'Marathi')]),
  ];

  void send(String what, [Object? value]) => TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger.handlePlatformMessage(
    'keyless/events',
    const StandardMethodCodec().encodeSuccessEnvelope({'what': what, 'value': value}),
    null,
  );

  Future<Object?> answer(MethodCall c) async {
    calls.add('${c.method} ${c.arguments ?? ''}'.trim());
    switch (c.method) {
      case 'status':
        return status;
      case 'settings':
        return settings;
      case 'history':
        return history;
      case 'packs':
        return packs;
      case 'set':
        final a = c.arguments as Map;
        settings[a['key'] as String] = a['value'] as Object;
        send('settings');
      case 'clearHistory':
        history = [];
        send('history');
    }
    return null;
  }
}

void main() {
  late FakePhone phone;

  Future<void> open(WidgetTester t, {double textScale = 1}) async {
    t.view.physicalSize = const Size(1080, 2400);
    t.view.devicePixelRatio = 3;
    t.platformDispatcher.textScaleFactorTestValue = textScale;
    addTearDown(t.view.reset);
    addTearDown(t.platformDispatcher.clearAllTestValues);
    final m = t.binding.defaultBinaryMessenger;
    m.setMockMethodCallHandler(const MethodChannel('keyless'), phone.answer);
    m.setMockMethodCallHandler(const MethodChannel('keyless/events'), (_) async => null);
    final d = Device();
    await d.start();
    await t.pumpWidget(Keyless(device: d));
    await t.pumpAndSettle();
  }

  setUp(() => phone = FakePhone());

  testWidgets('setup can only be finished with both permissions', (t) async {
    phone.settings['setupDone'] = false;
    phone.status['accessibility'] = phone.status['running'] = false;
    await open(t);
    final start = find.widgetWithText(FilledButton, 'Start using Keyless');
    expect(t.widget<FilledButton>(start).onPressed, isNull);
    phone.status['accessibility'] = phone.status['running'] = true;
    phone.send('service');
    await t.pumpAndSettle();
    await t.tap(start);
    await t.pumpAndSettle();
    expect(find.text('Try it'), findsOneWidget);
  });

  testWidgets('accessibility settings open only after agreeing', (t) async {
    phone.settings['setupDone'] = false;
    phone.status['accessibility'] = phone.status['running'] = false;
    await open(t);
    Future<void> ask(String answer) async {
      final button = find.widgetWithText(FilledButton, 'Open settings').first;
      await t.ensureVisible(button);
      await t.pumpAndSettle();
      await t.tap(button);
      await t.pumpAndSettle();
      expect(find.textContaining('AccessibilityService API'), findsOneWidget);
      expect(phone.calls, isNot(contains('openAccessibility')));
      await t.tap(find.text(answer));
      await t.pumpAndSettle();
    }

    await ask('Not now');
    expect(phone.calls, isNot(contains('openAccessibility')));
    await ask('Agree');
    expect(phone.calls, contains('openAccessibility'));
  });

  testWidgets('home says what is missing', (t) async {
    phone.status['running'] = false;
    await open(t);
    expect(find.textContaining('Android has stopped it'), findsOneWidget);
    expect(find.text('Microphone'), findsNothing);
  });

  testWidgets('history shows, and clears only after asking', (t) async {
    phone.history = [
      {'id': DateTime.now().millisecondsSinceEpoch, 'text': 'See you at six.', 'app': 'Messages', 'lang': 'en', 'seconds': 2.0},
    ];
    await open(t);
    expect(find.text('See you at six.'), findsOneWidget);
    expect(find.textContaining('Messages'), findsOneWidget);
    await t.tap(find.text('Clear'));
    await t.pumpAndSettle();
    await t.tap(find.text('Cancel'));
    await t.pumpAndSettle();
    expect(find.text('See you at six.'), findsOneWidget);
    await t.tap(find.text('Clear'));
    await t.pumpAndSettle();
    await t.tap(find.descendant(of: find.byType(AlertDialog), matching: find.text('Clear')));
    await t.pumpAndSettle();
    expect(find.text('See you at six.'), findsNothing);
  });

  testWidgets('choosing a language downloads its pack; the last one stays', (t) async {
    await open(t);
    await t.tap(find.byTooltip('Settings'));
    await t.pumpAndSettle();
    await t.tap(find.text('Languages'));
    await t.pumpAndSettle();
    await t.tap(find.text('English').first);
    await t.pump();
    expect(find.text('Keep at least one language.'), findsOneWidget);
    await t.tap(find.text('Hindi'));
    await t.pumpAndSettle();
    expect(phone.calls, contains('download hi'));
    expect(phone.settings['languages'], ['en', 'hi']);
    expect(find.text('Download 32 MB'), findsOneWidget);
  });

  testWidgets('words are added once and removed', (t) async {
    await open(t);
    await t.tap(find.byTooltip('Settings'));
    await t.pumpAndSettle();
    await t.tap(find.text('Your words'));
    await t.pumpAndSettle();
    for (var i = 0; i < 2; i++) {
      await t.enterText(find.byType(TextField), '  Adarsh ');
      await t.testTextInput.receiveAction(TextInputAction.done);
      await t.pumpAndSettle();
    }
    expect(phone.settings['words'], ['Adarsh']);
    await t.tap(find.byTooltip('Remove Adarsh'));
    await t.pumpAndSettle();
    expect(phone.settings['words'], isEmpty);
  });

  testWidgets('settings link to the privacy policy', (t) async {
    await open(t);
    await t.tap(find.byTooltip('Settings'));
    await t.pumpAndSettle();
    await t.scrollUntilVisible(find.text('Privacy policy'), 200, scrollable: find.byType(Scrollable).first);
    await t.ensureVisible(find.text('Privacy policy'));
    await t.pumpAndSettle();
    await t.tap(find.text('Privacy policy'));
    expect(phone.calls, contains('openPrivacy'));
  });

  testWidgets('nothing overflows with very large text', (t) async {
    phone.settings['setupDone'] = false;
    phone.status.updateAll((_, _) => false);
    await open(t, textScale: 2);
    await t.scrollUntilVisible(find.byIcon(Icons.keyboard_alt_outlined), 200, scrollable: find.byType(Scrollable).first);
    await t.ensureVisible(find.text('Open settings').first);
    await t.pumpAndSettle();
    await t.tap(find.text('Open settings').first);
    await t.pumpAndSettle();
    await t.tap(find.text('Not now'));
    await t.pumpAndSettle();
    phone.settings['setupDone'] = true;
    phone.send('settings');
    await t.pumpAndSettle();
    await t.tap(find.byTooltip('Settings'));
    await t.pumpAndSettle();
    await t.drag(find.byType(ListView), const Offset(0, -900));
    await t.pumpAndSettle();
    expect(t.takeException(), isNull);
  });
}
