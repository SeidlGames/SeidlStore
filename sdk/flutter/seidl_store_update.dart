// Drop-in update check for a Flutter Seidl app (Seidl Games). Copy into lib/, then at startup:
//
//     final update = await SeidlStoreUpdate.check(
//       package: 'eu.seidl.games',
//       installedVersionCode: int.parse((await PackageInfo.fromPlatform()).buildNumber),
//     );
//     if (update != null) { /* show one quiet line; on tap: launchUrl(update.uri) */ }
//
// Reads the Seidl Store catalogue at most once in [checkInterval] (cached with
// shared_preferences-free means: a small file in the app's support directory), compares the
// catalogue's versionCode with the installed one. [Update.uri] is seidlstore://app/<package> when
// Seidl Store is installed (url_launcher's canLaunchUrl tells), else the store's release page.
// dart:io and dart:convert only. Source: SeidlStore/sdk/flutter/seidl_store_update.dart.
import 'dart:convert';
import 'dart:io';

class SeidlStoreUpdate {
  static const catalogUrl =
      'https://raw.githubusercontent.com/SeidlGames/SeidlStore/main/catalog/apps.json';
  static const storeReleases = 'https://github.com/SeidlGames/SeidlStore/releases';
  static const checkInterval = Duration(hours: 6);

  final String versionName;
  final int versionCode;
  final String package;

  const SeidlStoreUpdate(this.versionName, this.versionCode, this.package);

  /// The app's page in Seidl Store; fall back to [releasesUri] when canLaunchUrl says no.
  Uri get storeUri => Uri.parse('seidlstore://app/$package');
  Uri get releasesUri => Uri.parse(storeReleases);

  /// The newer version, or null (up to date, offline, or checked recently with nothing new).
  /// [cacheDir] holds the last answer (e.g. getApplicationSupportDirectory()); null = no cache.
  static Future<SeidlStoreUpdate?> check({
    required String package,
    required int installedVersionCode,
    Directory? cacheDir,
    bool force = false,
  }) async {
    final cache = cacheDir == null ? null : File('${cacheDir.path}/seidl_store_update.json');
    Map<String, dynamic>? entry;
    if (!force && cache != null && cache.existsSync()) {
      try {
        final saved = jsonDecode(cache.readAsStringSync()) as Map<String, dynamic>;
        final checked = DateTime.fromMillisecondsSinceEpoch(saved['checked'] as int);
        if (DateTime.now().difference(checked) < checkInterval) {
          entry = saved['entry'] as Map<String, dynamic>?;
          return _compare(entry, installedVersionCode, package);
        }
      } catch (_) {}
    }
    try {
      entry = await _fetchEntry(package);
    } catch (_) {
      return null;
    }
    cache?.writeAsStringSync(jsonEncode({
      'checked': DateTime.now().millisecondsSinceEpoch,
      'entry': entry,
    }));
    return _compare(entry, installedVersionCode, package);
  }

  static SeidlStoreUpdate? _compare(Map<String, dynamic>? entry, int installed, String package) {
    if (entry == null) return null;
    final code = (entry['versionCode'] as num?)?.toInt() ?? 0;
    if (code <= installed) return null;
    return SeidlStoreUpdate(entry['versionName'] as String? ?? '', code, package);
  }

  static Future<Map<String, dynamic>?> _fetchEntry(String package) async {
    final client = HttpClient()..connectionTimeout = const Duration(seconds: 10);
    try {
      final request = await client.getUrl(Uri.parse(catalogUrl));
      final response = await request.close();
      if (response.statusCode != 200) return null;
      final body = await response.transform(utf8.decoder).join();
      final apps = (jsonDecode(body) as Map<String, dynamic>)['apps'] as List<dynamic>? ?? [];
      for (final app in apps.cast<Map<String, dynamic>>()) {
        if (app['package'] == package) return app;
      }
      return null;
    } finally {
      client.close();
    }
  }
}
