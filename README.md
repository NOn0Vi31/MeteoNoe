# Météo Noé

Widget Android de météo pour Noé (31410), alimenté par l'API Open-Meteo.

Consultez [la présentation et le schéma d'architecture](docs/architecture.md)
pour comprendre les fonctions de l'application et le flux de mise à jour.

## Compilation

Ouvrir le dossier du dépôt dans Android Studio, ou compiler en ligne de commande
avec JDK 17, Gradle 8.7 et le SDK Android (API 34) :

```sh
gradle assembleDebug
```

L'APK de débogage est généré dans
`app/build/outputs/apk/debug/app-debug.apk`. Le workflow GitHub Actions le
compile à chaque push et publie cet APK comme artefact.

## Revue des changements et maintenance

Dans Copilot, sélectionnez l'agent **MeteoNoe Maintenance** (`.github/agents/meteonoe-maintenance.agent.md`)
pour obtenir une liste priorisée des actions requises pour une modification,
une nouvelle fonctionnalité ou la maintenance du dépôt. Il vérifie notamment
les tests, la documentation, la compatibilité Android/widget et le build.
L'agent est consultatif et doit être lancé manuellement.
