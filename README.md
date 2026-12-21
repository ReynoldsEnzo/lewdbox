# R34 Browser (Android)

[![Télécharger l'APK](https://img.shields.io/badge/Télécharger-Dernière%20Release%20APK-4ade80?style=for-the-badge&logo=android&logoColor=0a210b)](https://github.com/reynoldsenzobeta-dotcom/r34-browser-android/releases/latest)

Client Android natif **100 % gratuit, open-source, sans pub et sans abonnement** multi-sources pour Android (optimisé Samsung Galaxy / écrans AMOLED).

Construit en **Kotlin + Jetpack Compose + Material 3 + Media3 ExoPlayer + Coil + Room**.

---

## Fonctionnalités (v2.1.0)

- **Multi-Sources unifiées** : bascule en 1 tap entre **Rule34.xxx** (tri par **Meilleur score** par défaut), **RedGIFs** (API v2 HD avec son), **Reddit** (n'importe quel subreddit `r/...`, favoris de subreddits, résolution native des vidéos `v.redd.it`, galeries et liens RedGIFs intégrés), **Danbooru**, **e621**, **Gelbooru** et **Realbooru**. Autocomplétion adaptée par source, vue Grille (2–4 colonnes) ou Feed vertical, badge **Son** et multi-sélection.
- **Onglet Mangas / Doujinshis multi-sources** : **HentaiFox**, **nhentai** (avec recherche par code `#177013` + pont WebView intégré pour validation Cloudflare si demandée) et **E-Hentai** :
  - Filtre de langue rapide (`Français`, `English`, `日本語`, `Toutes`).
  - Lecteur natif **3 modes** : **Scroll vertical (Webtoon)**, **Manga (Droite → Gauche)** et **Pages (Gauche → Droite)** avec zoom pincement/double-tap, barre de navigation rapide, reprise automatique à la dernière page lue et **téléchargement complet de tomes hors-ligne**.
- **Mode Reels Vidéos plein écran** : swipe vertical façon TikTok/Reels pour enchaîner uniquement les clips vidéo en boucle avec son, double-tap favori, vitesse `0.5×–2×` et téléchargement direct.
- **Visionneuse plein écran AMOLED** :
  - Swipe horizontal fluide avec **préchargement automatique** des 2 images suivantes.
  - **Lecteur Comic HD tuilé (`BitmapRegionDecoder`)** pour lire les comics longs en résolution native à 100 % de la largeur sans flou ni pixellisation.
  - Zoom jusqu'à `8×`, double-tap zoom/dézoom animé, swipe vers le bas pour fermer, mode **Diaporama**, gestes verticaux luminosité/volume sur les vidéos, tags colorés par catégorie et commentaires.
- **Onglet dédié « Téléchargements » (100 % hors-ligne)** : regroupe automatiquement **tous** tes téléchargements (Galerie publique **et** Privé `.nomedia` **et** Mangas complets), avec recherche hors-ligne par tag/titre, filtres, file d'attente en direct et suppression directe.
- **Favoris, Collections & Confidentialité** : favoris illimités (Posts + Mangas), collections personnalisées avec téléchargement en masse, import de tes favoris `rule34.xxx`, verrouillage biométrique/PIN, écran discret (`FLAG_SECURE`), icône discrète (*« Notes »*), 5 thèmes d'accent + Noir AMOLED pur (`#000000`), export/import JSON.

---

## Installation (APK)

1. Télécharge le dernier fichier `.apk` depuis l'onglet **Releases** de ce dépôt.
2. Installe l'APK sur ton téléphone Android (autorise les sources inconnues si demandé).
3. Pour **Rule34.xxx**, touche **Récupérer ma clé API (gratuit)** au lancement (ou colle ton `user_id` + `api_key` dans **Réglages**). **Danbooru**, **e621**, **Realbooru**, **HentaiFox** et **E-Hentai** fonctionnent immédiatement sans clé.

---

## Compiler soi-même

Prérequis : **JDK 17 ou 21** + **Android SDK (API 35)**.

```bash
./gradlew assembleRelease
```

---

## Licence

Distribué sous licence [MIT](LICENSE). Projet indépendant non affilié aux plateformes tierces consultées.
