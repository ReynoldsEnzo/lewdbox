# R34 Browser (Android)

Client Android natif **100 % gratuit, open-source, sans pub et sans abonnement** pour naviguer confortablement sur `rule34.xxx` (optimisé pour Samsung Galaxy / écrans AMOLED).

Construit en **Kotlin + Jetpack Compose + Material 3 + Media3 ExoPlayer + Coil + Room**.

---

## Fonctionnalités

- **Grille adaptative & Feed vertical** : 2, 3 ou 4 colonnes, chargement infini, tri (Récents, Meilleur score, Mis à jour, Aléatoire), filtres rapides (Images, Vidéos, Animés/GIF), badge **Son** sur les vidéos audio et bouton retour en haut.
- **Recherche multi-tags avancée** : autocomplétion en temps réel, chips inclure (`tag`) / exclure (`-tag`), filtres rapides, recherches sauvegardées accessibles en 1 tap et historique.
- **Visionneuse plein écran AMOLED** :
  - Swipe horizontal fluide avec **préchargement automatique** des 2 images suivantes.
  - **Lecteur Comic HD tuilé (`BitmapRegionDecoder`)** pour lire les images très longues en qualité native sans flou ni perte de détails, avec scroll vertical et zoom.
  - Zoom pincement jusqu'à `8×`, double-tap zoom/dézoom animé, swipe vers le bas pour fermer.
  - **Lecteur vidéo natif Media3 / ExoPlayer** (MP4/WebM en boucle, double-tap `-5s`/`+5s`, vitesse `0.5×–2×`, gestes verticaux luminosité/volume, pause auto en arrière-plan).
  - Mode **Diaporama** (`3s` / `5s` / `8s`), fiche complète avec **tags colorés par catégorie** (Artiste, Série, Personnage, Meta), liens vers les variations/séries (`parent_id`) et commentaires.
- **Bibliothèque 100 % locale & illimitée** : Favoris (avec recherche, filtres et tri), import de tes favoris rule34.xxx, Collections personnalisées (avec téléchargement en masse), Historique, et onglet **Hors-ligne** pour les téléchargements privés (`.nomedia`).
- **Confidentialité & Personnalisation** : Verrouillage biométrique/PIN, écran discret (`FLAG_SECURE`), icône discrète (*« Notes »*), blacklist globale, 5 thèmes d'accentuation + Noir AMOLED pur (`#000000`), export/import JSON de ta bibliothèque.
- **Configuration API simplifiée + Mode Web intégré** : assistant intégré pour récupérer gratuitement ton `user_id` + `api_key` sur `rule34.xxx`, ou onglet Web intégré.

---

## Installation (APK)

1. Télécharge le dernier fichier `.apk` depuis l'onglet **Releases** de ce dépôt.
2. Ouvre l'APK sur ton téléphone Android (autorise les sources inconnues si demandé).
3. Au premier lancement, touche **Récupérer ma clé API (gratuit)** dans l'app (ou colle ton `user_id` et ta `api_key` depuis *rule34.xxx → Account → Options* dans **Réglages**).

---

## Compiler soi-même

Prérequis : **JDK 17 ou 21** + **Android SDK (API 35)**.

```bash
./gradlew assembleRelease
```

L'APK compilé se trouve dans `app/build/outputs/apk/release/app-release.apk`.

### Optionnel : pré-remplir une clé API ou un keystore pour un build local personnel

Ajoute ces clés dans `local.properties` (fichier ignoré par Git) :

```properties
r34.userId=TON_USER_ID
r34.apiKey=TA_CLE_API
signing.storeFile=release.keystore
signing.storePassword=TON_MOT_DE_PASSE
signing.keyAlias=TON_ALIAS
signing.keyPassword=TON_MOT_DE_PASSE
```

---

## Licence

Distribué sous licence [MIT](LICENSE). Ce projet est un client indépendant non affilié à `rule34.xxx`.
