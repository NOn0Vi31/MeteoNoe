# Présentation et architecture

## À quoi sert l'application ?

Météo Noé est une application Android centrée sur un widget d'écran d'accueil
pour la commune de Noé (Haute-Garonne), aux coordonnées configurées dans
`WeatherApi`. Elle récupère les prévisions auprès de l'API Open-Meteo, sans clé
d'API, et affiche les conditions courantes, les quatre prochaines prévisions
horaires disponibles et un résumé de la première alerte détectée.

L'écran de lancement explique comment ajouter le widget. Il ne contient pas de
réglages météo. L'utilisateur peut toucher le widget pour demander une
actualisation immédiate. WorkManager planifie également une actualisation
périodique toutes les 30 minutes, lorsque le widget est mis à jour et que le
réseau est disponible.

### Alertes météo

L'application examine jusqu'à 12 heures prévisionnelles disponibles dans la
réponse Open-Meteo et ne conserve qu'une alerte par type :

| Type | Détection |
| --- | --- |
| Orage avec grêle | Code météo WMO 96 à 99 |
| Orage | Code météo WMO 95 |
| Risque de grêle | CAPE supérieur à 1500 et précipitations supérieures à 4 mm |
| Fortes pluies | Précipitations supérieures à 10 mm |
| Vent fort | Vitesse du vent supérieure à 80 km/h |

Le widget affiche le premier type d'alerte trouvé. Les notifications système
sont envoyées pour les orages, la grêle et le vent fort ; les fortes pluies sont
signalées dans le widget seulement. Sur Android 13 et versions ultérieures, la
permission de notification doit être accordée pour que les notifications
s'affichent. En touchant une notification, l'utilisateur ouvre la page de
prévisions Météo-France dans son navigateur.

Si une récupération échoue, le widget affiche « Erreur réseau » et le travail
est marqué pour réessai.

## Architecture

```mermaid
flowchart TD
    User[Utilisateur]
    Home[Écran d'accueil Android]
    Widget[Widget RemoteViews]
    Provider[WeatherWidgetProvider]
    Worker[WeatherWorker<br/>CoroutineWorker]
    WM[WorkManager]
    API[WeatherApi<br/>HTTP + parsing + alertes]
    OpenMeteo[API Open-Meteo]
    Notify[AlertNotification]
    AndroidNotifications[Notifications Android]
    Settings[SettingsActivity<br/>instructions d'installation]
    MFR[Page de prévisions Météo-France]

    User -->|Ajoute ou consulte| Home
    Home --> Widget
    Home -->|Ouvre l'application| Settings
    User -->|Touche le widget| Provider
    Provider -->|Actualisation immédiate| WM
    Provider -->|Planification périodique: 30 min| WM
    WM --> Worker
    Worker --> API
    API -->|Requête HTTPS, prévisions locales| OpenMeteo
    OpenMeteo -->|JSON météo| API
    API -->|WeatherData et alertes| Worker
    Worker -->|Données formatées| Provider
    Provider -->|Met à jour les vues| Widget
    Provider -->|Orage, grêle ou vent| Notify
    Notify --> AndroidNotifications
    User -->|Touche une notification| MFR
    Worker -.->|Échec: affiche l'erreur et réessaie| WM
```

### Responsabilités principales

- **`WeatherWidgetProvider`** reçoit les événements du widget, démarre et
  planifie le travail de fond, construit les `RemoteViews` et met à jour le
  widget.
- **`WeatherWorker`** effectue le chargement hors du thread d'interface,
  transmet les données au widget et demande un nouvel essai après un échec.
- **`WeatherApi`** appelle Open-Meteo, transforme la réponse JSON en modèles
  météo, prépare les prochaines heures et applique les règles d'alerte.
- **`AlertNotification`** vérifie la permission, crée le canal de notification
  Android et associe chaque notification à la page météo Météo-France.
- **`SettingsActivity`** présente des instructions d'installation ; elle ne
  réalise pas de configuration de compte ou de localisation.

L'application n'a pas de serveur ni de base de données : le téléphone appelle
directement Open-Meteo sur Internet. La localisation est fixe dans le code ;
il n'y a pas de sélection de ville ou de suivi GPS.

## Build

Le projet utilise Gradle 9.9.4, Android Gradle Plugin 9.5.3 avec le support
Kotlin intégré, JDK 17 et compile pour l'API Android 37 (minimum API 26). La
cible de bytecode Kotlin suit la compatibilité Java configurée à 17. Il cible
Android 14 (API 34) pour éviter de modifier le comportement runtime lors d'une
mise à jour des dépendances. Pour les commandes de build et le téléchargement
de l'APK produit par GitHub Actions, voir le [README](../README.md#compilation).
