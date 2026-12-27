# Météo Noé

Widget Android de météo pour Noé (31410), alimenté par l'API Open-Meteo.

## Compilation

Ouvrir le dossier du dépôt dans Android Studio, ou compiler en ligne de commande
avec JDK 17, Gradle 8.7 et le SDK Android (API 34) :

```sh
gradle assembleDebug
```

L'APK de débogage est généré dans
`app/build/outputs/apk/debug/app-debug.apk`. Le workflow GitHub Actions le
compile à chaque push et publie cet APK comme artefact.
