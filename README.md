# NextManager

Client Android natif (Kotlin, Jetpack Compose) pour NextDNS, basé sur l'API officielle (https://docs.nextdns.io/).

## Connexion
Clé API (my.nextdns.io → Compte → API), stockée chiffrée via l'Android Keystore. Pas de login email/mot de passe : l'API ne le prend pas en charge officiellement.

## Écrans
- **Statut** : NextDNS actif ou non sur ce téléphone (test.nextdns.io + DNS privé Android), profil utilisé, statistiques sur 24 h, liste des profils, points de terminaison (DoT, DoH, IPv6, IP liée) et guides de configuration par plateforme.
- **Listes** : allowlist et denylist (ajout, activation/désactivation, suppression), rewrites.
- **Logs** : filtres par statut (bloqués, autorisés…), par appareil, recherche, mode « En direct », chargement continu. Toucher une entrée pour l'autoriser ou la bloquer.
- **Réglages** : sécurité, confidentialité (listes de blocage, traqueurs natifs), contrôle parental (services, catégories), paramètres (logs, conservation, page de blocage, performance), renommage, effacement des logs.

## Build
```
gradlew assembleDebug
```
`local.properties` pointe vers le SDK (`sdk.dir`). APK : `app/build/outputs/apk/debug/app-debug.apk`.

## Langues
Textes dans `app/src/main/res/values/strings.xml` (anglais, par défaut) et `values-fr/strings.xml`. Ajouter une langue : copier ce fichier dans `values-xx/`, traduire, recompiler ; elle apparaît d'elle-même dans le menu de l'app et dans les réglages Android (Android 13+).
