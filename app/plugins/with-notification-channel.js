const { withAndroidManifest, withMainApplication } = require('expo/config-plugins');

const CHANNEL_ID = 'substitutions';
const CHANNEL_NAME = 'Substituições';
const NEEDED_ID = 'substitute-needed';
const NEEDED_NAME = 'Aulas sem substituto';
const NEEDED_DESCRIPTION =
  'Avisos de aulas sem substituto em que você está livre. Você pode silenciar só estes avisos aqui.';
const IMPORTS = [
  'android.app.NotificationChannel',
  'android.app.NotificationManager',
  'android.os.Build',
];

function withChannel(config) {
  return withMainApplication(config, (mod) => {
    let source = mod.modResults.contents;
    if (source.includes(`"${NEEDED_ID}"`)) return mod;
    const missing = IMPORTS.filter((name) => !source.includes(`import ${name}\n`));
    source = source.replace(
      /^(package [^\n]+\n)/m,
      `$1\n${missing.map((name) => `import ${name}`).join('\n')}\n`,
    );
    source = source.replace(
      /super\.onCreate\(\)/,
      `super.onCreate()
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val notifications = getSystemService(NotificationManager::class.java)
      notifications.createNotificationChannel(
        NotificationChannel("${CHANNEL_ID}", "${CHANNEL_NAME}", NotificationManager.IMPORTANCE_HIGH)
      )
      notifications.createNotificationChannel(
        NotificationChannel("${NEEDED_ID}", "${NEEDED_NAME}", NotificationManager.IMPORTANCE_HIGH)
          .apply { description = "${NEEDED_DESCRIPTION}" }
      )
    }`,
    );
    mod.modResults.contents = source;
    return mod;
  });
}

function withDefaultChannel(config) {
  return withAndroidManifest(config, (mod) => {
    const application = mod.modResults.manifest.application?.[0];
    if (!application) return mod;
    const name = 'com.google.firebase.messaging.default_notification_channel_id';
    application['meta-data'] = (application['meta-data'] ?? []).filter(
      (item) => item.$['android:name'] !== name,
    );
    application['meta-data'].push({
      $: { 'android:name': name, 'android:value': CHANNEL_ID, 'tools:replace': 'android:value' },
    });
    mod.modResults.manifest.$['xmlns:tools'] ??= 'http://schemas.android.com/tools';
    return mod;
  });
}

module.exports = (config) => withDefaultChannel(withChannel(config));
