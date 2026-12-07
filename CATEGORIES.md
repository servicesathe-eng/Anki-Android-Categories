# AnkiDroid Catégories — prototype 0.3

Modification indépendante non officielle d'AnkiDroid, sous GPL-3.0-or-later.
Base amont : 292fe1c6df8d1ccd2f1e0532b566ef4217423985.

## Utilisation

Dans le navigateur de cartes, ajouter des étiquettes comme `Niveau::HSK4`, `Thème::Cuisine`, `Grammaire::Verbe`. Les étiquettes plates HSK4 sont également reconnues. Dans le menu de l'accueil, choisir Catégories pour basculer depuis les paquets classiques, puis Classer par… pour choisir les axes dans l'ordre souhaité. Appuyer sur une branche pour la déplier ; appui long sur un groupe (ou appui simple sur une feuille) pour parcourir ou réviser ses cartes. Le bouton Paquets revient à la liste native. Le mode et l'ordre sont mémorisés dans les préférences du profil. Les vues ne dupliquent pas les cartes.

## Limites

L'arborescence est chargée à la demande ; après un rechargement de la collection, les branches se replient. Les catégories sont créées avec les outils d'étiquettes existants. Chaque groupe affiche le total, les nouvelles cartes et les cartes dues éligibles (hors cartes suspendues, enfouies et déjà dans un paquet filtré). Les nombres sont calculés avant les limites quotidiennes du planificateur ; ils ne sont donc pas des quotas de session. Les groupes peuvent se chevaucher.
Le constructeur de paquet filtré déplace temporairement les cartes. Vérifier la replanification, la limite et le second filtre avant validation. Les cartes suspendues, enfouies ou déjà dans un autre paquet filtré peuvent être exclues. FSRS et le schéma de collection restent inchangés.

## Compilation et validation

Suivre la documentation de développement amont (https://github.com/ankidroid/Anki-Android/wiki/Contributing), initialiser les sous-modules, puis lancer :

```sh
git submodule update --init --recursive
./gradlew :AnkiDroid:assemblePlayDebug
```

Sous Windows, utiliser gradlew.bat. L'APK se trouve dans AnkiDroid/build/outputs/apk/. Le build debug a un identifiant distinct de la version stable, mais peut entrer en conflit avec un autre build debug. Ne tester que sur une collection séparée, sans synchronisation de production.

Le workflow Categories prototype Android build (Actions, branche categories-v0.1) compile un APK debug, exécute les tests de catégories et DeckPickerInsetsTest. En cas de succès, récupérer l'artefact categories-debug-apk. Ne pas considérer le prototype validé avant le résultat du workflow et les tests sur appareil. Tester l'ordre croisé, les chevauchements, les intersections vides, la rotation, les grandes collections, et la progression lors de révisions filtrées. Ne pas fusionner dans main avant validation. 

## Historique de validation

- 0.2 : compilation Kotlin réussie dans la suite native Ubuntu ; 4 705 tests exécutés, 1 échec d'insets du DeckPicker et 103 ignorés. Le workflow APK a échoué avant Gradle, lors de l'installation du paquet SDK obsolète `tools`. Le lint Kotlin a également échoué.
- 0.3 : le panneau de catégories n'est attaché à la vue qu'en mode Catégories, afin d'isoler le mode classique ; correction du workflow SDK et du format Kotlin, nouveaux compteurs et tests d'intersection sur une vraie collection. Les résultats des nouvelles validations restent à confirmer.

## Suite prévue

1. Compilation et tests Android.
2. Validation de l'arborescence permanente et des préférences par profil, notamment en mode tablette et après rotation.
3. Gestion des catégories dans une interface dédiée et optimisation des performances.
4. Validation des révisions et de la synchronisation, puis APK indépendant.
