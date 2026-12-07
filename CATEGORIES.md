# AnkiDroid Catégories — prototype 0.4

Modification indépendante non officielle d'AnkiDroid, sous GPL-3.0-or-later.
Base amont : 292fe1c6df8d1ccd2f1e0532b566ef4217423985.

## Utilisation

Dans le navigateur de cartes, ajouter des étiquettes comme `Niveau::HSK4`, `Thème::Cuisine`, `Grammaire::Verbe`. Les étiquettes plates HSK4 sont aussi reconnues. Dans le menu de l'accueil, choisir Catégories pour basculer depuis les paquets classiques.

- Classer par… : sélectionner les axes dans l'ordre souhaité.
- Classements favoris : enregistrer, réutiliser, remplacer ou supprimer jusqu'à 50 ordres d'axes par profil. Le périmètre de paquet est un réglage distinct.
- Tous les paquets / paquet d'origine : limiter les recherches à un paquet réel et ses enfants, sans changer l'ordre des axes. Le choix est mémorisé par identifiant de paquet. Si le paquet disparaît, le périmètre ne s'élargit pas automatiquement.
- Appui simple : déplier une branche, ou afficher les actions d'une feuille. Appui long : afficher les actions d'un groupe.
- Ajouter une catégorie : choisir un nom hiérarchique, par exemple `Thème::Cuisine`, et confirmer l'affectation aux notes du groupe. Les tags existants sont préservés.
- Renommer / retirer : uniquement les tags hiérarchiques littéraux ; opérations globales y compris les descendants, avec confirmation explicite, sans suppression de notes ou cartes. Le moteur natif fournit l'annulation. Le renommage refuse les collisions.
- Réviser : choisir dues, nouvelles ou les deux, puis une session rapide de 20, 50 ou 100 cartes ou les paramètres avancés natifs.
- Paquets : revenir à la liste classique.

## Limites et sécurité des données

La classification et les favoris ne dupliquent pas les cartes. Les compteurs sont calculés avant limites quotidiennes du planificateur et les groupes peuvent se chevaucher. Les branches se replient après rechargement. Les catégories sont des tags attachés aux notes : une note à plusieurs cartes partage ses catégories. Les favoris sont locaux au profil, non synchronisés ; les tags utilisent la synchronisation native. Un axe vide sans note n'est pas encore géré. Les noms réservés à la recherche ne sont pas acceptés pour les opérations d'édition.

La révision rapide crée un nouveau paquet filtré natif, avec nom unique, replanification activée et limite explicite. Elle peut dépasser les quotas quotidiens classiques ; les cartes suspendues, enfouies ou déjà dans un paquet filtré sont exclues. Les cartes sont temporairement déplacées ; vider ou supprimer le paquet filtré par les outils natifs pour les rendre à leur paquet d'origine. Les sessions ne sont pas supprimées automatiquement. Les paramètres avancés restent disponibles. Le moteur FSRS et le schéma de collection restent inchangés.

## Compilation et validation

Suivre la documentation de développement amont (https://github.com/ankidroid/Anki-Android/wiki/Contributing), initialiser les sous-modules, puis lancer :

```sh
git submodule update --init --recursive
./gradlew :AnkiDroid:assemblePlayDebug
./gradlew :AnkiDroid:testPlayDebugUnitTest --tests 'com.ichi2.anki.categories.*' --tests 'com.ichi2.anki.DeckPickerInsetsTest'
```

Sous Windows, utiliser gradlew.bat. L'APK est dans AnkiDroid/build/outputs/apk/. Le build debug a un identifiant distinct de la version stable, mais peut entrer en conflit avec un autre build debug. Ne tester que sur une collection séparée, sans synchronisation de production.

Le workflow Categories prototype Android build (Actions, branche categories-v0.1) compile un APK debug, puis exécute les tests de catégories et DeckPickerInsetsTest. L'artefact categories-debug-apk-experimental est publié après compilation, sans garantie de tests réussis ; categories-debug-apk n'est publié que si les tests ciblés passent. Le second artefact ne signifie pas que tous les tests natifs et les tests sur appareil sont validés.

## Historique de validation

- 0.2 : compilation Kotlin réussie dans la suite native Ubuntu ; 4 705 tests exécutés, 1 échec d'insets et 103 ignorés. Le workflow APK a échoué avant Gradle lors de l'installation du paquet SDK obsolète tools ; lint Kotlin en échec.
- 0.3 : la tâche assemblePlayDebug a réussi. Le workflow a échoué ensuite sur la compilation du nouveau test CategorySearchTest (paramètre notetype manquant) ; le lint signale aussi une chaîne de méthodes mal formatée dans CategoryIndexTest.
- 0.4 : ces deux erreurs ont été corrigées. Ajout des favoris, du périmètre par paquet, des mutations de tags confirmées et des sessions rapides avec nouveaux tests de collection. La compilation et les tests de cette nouvelle version restent à vérifier.

## Suite prévue

1. Vérifier compilation, tests ciblés, suite native et qualité Kotlin.
2. Tester sur téléphone et tablette avec une collection de démonstration ; vérifier l'annulation, la rotation et les révisions filtrées.
3. Améliorer l'éditeur de catégories, y compris les axes sans cartes, la gestion individuelle et les performances sur grandes collections.
4. Valider les révisions FSRS et la synchronisation puis préparer un APK avec identité et signature indépendantes (auditer les autorités et l'API).
5. Fusionner seulement après validation.
