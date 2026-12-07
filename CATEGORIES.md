# AnkiDroid Catégories — prototype 0.5

Modification indépendante non officielle d'AnkiDroid, sous GPL-3.0-or-later.
Base amont : 292fe1c6df8d1ccd2f1e0532b566ef4217423985.

## Interface principale

La page Classification remplace par défaut la liste des paquets. Elle conserve le thème, les couleurs, la barre d'outils, le logo et les composants natifs de l'application. Aucun nouveau logo n'est prévu. Les paquets réels restent disponibles dans le menu « Paquets techniques » pour les imports, les réglages natifs et les sessions filtrées. Le choix du mode est mémorisé par profil.

Ajouter un critère, choisir un axe puis sa valeur. Pour HSK uniquement, choisir « Uniquement », « Au moins » ou « Au plus », puis un niveau de 1 à 9. Les bornes sont inclusives. Les niveaux de l'intervalle sont combinés par OU, les couches par ET. Les autres axes (thème, grammaire, etc.) utilisent une valeur exacte. Chaque axe est utilisable une fois ; le nombre de couches n'a pas de limite fixe autre que le nombre d'axes disponibles.

Appuyer sur une couche pour modifier son critère, monter, descendre ou retirer. Le résultat et ses compteurs se recalculent. Sans critère, toutes les cartes sont sélectionnées. Un critère indisponible ne doit jamais élargir le résultat à toute la collection. Les classements favoris sauvegardent désormais les valeurs, l'ordre et les comparaisons HSK, jusqu'à 50 par profil. Les anciens favoris d'ordre seul (0.4) restent stockés séparément mais ne sont pas migrés, car ils ne contiennent pas de valeurs. Le périmètre de paquet de 0.4 n'est plus proposé sur cet accueil.

### Exemple

Couche 1 : HSK — au moins HSK 2 (2 à 9).
Couche 2 : Thème — Nourriture.
Couche 3 : Grammaire — Nom.

Seules les cartes satisfaisant les trois critères sont sélectionnées. L'ordre des couches est modifiable mais n'altère pas l'intersection finale.

### Étiquettes

Les tags `HSK2`, `HSK::2`, `HSK::HSK2`, `Niveau::HSK2`, `Level::HSK2`, `等级::HSK2`, `级别::HSK2` sont reconnus comme niveaux. Les alias d'un niveau sont combinés par OU. Un tag groupé comme HSK7–9 ne permet pas de déduire le niveau individuel et n'est pas automatiquement ventilé. Les cartes sans niveau explicite ne correspondent pas aux comparaisons HSK. Les autres axes proviennent des tags hiérarchiques, par exemple `Thème::Nourriture`, `Grammaire::Nom` ; les tags plats restent dans un axe générique.

## Gestion et révision

Le bouton Gérer les catégories permet d'ajouter un tag aux notes sélectionnées (avec confirmation) et, si la dernière couche est un tag hiérarchique littéral non HSK, de le renommer ou le retirer globalement, descendants compris. Ces opérations natives ne suppriment pas les notes ou cartes. Utiliser l'annulation native si nécessaire.

Réviser : choisir dues, nouvelles ou les deux, puis une session rapide de 20, 50 ou 100 cartes ou les paramètres avancés natifs. La session rapide crée un paquet filtré à nom unique, avec replanification activée. Elle peut dépasser les quotas quotidiens classiques. Les cartes suspendues, enfouies ou déjà dans un paquet filtré sont exclues des compteurs éligibles. Les cartes sont temporairement déplacées ; vider ou supprimer le paquet filtré depuis les paquets techniques pour les rendre à leur paquet d'origine. Les sessions ne sont pas supprimées automatiquement. FSRS et le schéma de collection restent inchangés.

## Compilation et validation

```sh
git submodule update --init --recursive
./gradlew :AnkiDroid:assemblePlayDebug
./gradlew :AnkiDroid:testPlayDebugUnitTest --tests 'com.ichi2.anki.categories.*' --tests 'com.ichi2.anki.DeckPickerInsetsTest'
```

Sous Windows, utiliser gradlew.bat. L'APK est dans AnkiDroid/build/outputs/apk/. Ne tester que sur une collection séparée, sans synchronisation de production.

Le workflow Categories prototype Android build (Actions, branche categories-v0.1) publie categories-debug-apk-experimental après compilation et categories-debug-apk après tests ciblés. Ces artefacts ne sont pas des versions de production.

- 0.2 : compilation Kotlin réussie dans la suite native Ubuntu ; 4 705 tests exécutés, 1 échec d'insets et 103 ignorés. Le workflow APK a échoué avant Gradle lors de l'installation du paquet SDK obsolète tools ; lint Kotlin en échec.
- 0.3 : assemblePlayDebug a réussi ; compilation du nouveau test et formatage à corriger.
- 0.4 : corrections et fonctionnalités de gestion/favoris/révision ; validation interrompue par les commits suivants.
- 0.5 : nouvel accueil, modèle et recherche multicritères, tests de bornes HSK, alias, persistance, intersections et écran par défaut. Les fixtures de tests de la liste native sélectionnent explicitement le mode classique ; un test séparé exerce le nouveau mode par défaut. Compilation et tests de cette version restent à confirmer.

La vue tablette, le comportement des panneaux natifs et le rendu visuel réel restent à contrôler. Les contrôles Android n'ont pas encore été exécutés sur un appareil. Ne pas fusionner dans main avant validation.
