# Météo Noé

Widget Android de météo pour Noé (31410), alimenté par l'API Open-Meteo.

Consultez [la présentation et le schéma d'architecture](docs/architecture.md)
pour comprendre les fonctions de l'application et le flux de mise à jour.

## Compilation

Ouvrir le dossier du dépôt dans Android Studio, ou compiler en ligne de commande
avec JDK 17, Gradle 9.9.4 et le SDK Android (API 37) :

```sh
gradle assembleDebug
```

L'APK de débogage est généré dans
`app/build/outputs/apk/debug/app-debug.apk`. Le workflow GitHub Actions le
compile à chaque push et publie cet APK comme artefact.

Le projet compile avec le SDK Android 37 et cible toujours Android 14 (API 34) ;
le niveau cible est conservé séparément pour éviter un changement de
comportement Android dans cette mise à jour des dépendances.

## Revue des changements et maintenance

Dans Copilot, sélectionnez l'agent **MeteoNoe Maintenance** (`.github/agents/meteonoe-maintenance.agent.md`)
pour obtenir une liste priorisée des actions requises pour une modification,
une nouvelle fonctionnalité ou la maintenance du dépôt. Il vérifie notamment
les tests, la documentation, la compatibilité Android/widget et le build.
L'agent est consultatif et doit être lancé manuellement.
