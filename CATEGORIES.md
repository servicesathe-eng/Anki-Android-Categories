# AnkiDroid Catégories — prototype 0.6

Modification indépendante non officielle d'AnkiDroid, sous GPL-3.0-or-later.
Base amont : 292fe1c6df8d1ccd2f1e0532b566ef4217423985.

## Principe

L'accueil est une liste de paquets personnalisés, en réutilisant le layout original item_deck.xml et les couleurs natives des compteurs. Chaque paquet possède un identifiant stable, un nom et des couches de critères. Il ne contient pas de liste de cartes. La collection Anki reste la source de vérité : les mêmes cartes peuvent correspondre à plusieurs paquets, sans copie ni nouvel historique FSRS.

### Création et édition

Le bouton Ajouter un paquet et l'action native de création ouvrent l'éditeur de règles. Un nouveau paquet commence avec zéro couche. Ajouter autant de critères que souhaité, y compris plusieurs couches sur un même axe. Pour HSK 1 à 9 uniquement : Uniquement, Au moins, Au plus, bornes inclusives. Les autres axes utilisent des valeurs exactes. Les alternatives HSK sont combinées par OU, les couches par ET. Deux couches HSK permettent notamment un intervalle fermé (au moins 2 et au plus 4).

Choisir des tags existants ou saisir un nouveau critère personnalisé (par exemple Thème / Nourriture), même si aucune carte ne correspond encore. Les espaces dans un tag personnalisé sont remplacés par des underscores. Une prévisualisation indique le total correspondant. Appuyer sur une couche pour modifier, monter, descendre ou retirer. Le paquet n'est créé ou modifié qu'après Enregistrer. Enregistrer zéro couche inclut toute la collection, avec confirmation explicite.

Appui simple sur un paquet : choix de la session de révision ; appui long ou sur les compteurs : réviser, parcourir, modifier les critères, supprimer la définition. Supprimer une définition ne supprime aucune carte, note ou historique. Les noms identiques (sans distinction de casse) sont refusés. Les cartes importées ou retaguées rejoignent automatiquement les paquets correspondants après actualisation. Les compteurs de nouvelles cartes, apprentissage dû et révision due sont calculés avant limites quotidiennes du planificateur ; ils peuvent se recouper entre paquets.

### Étiquettes

Les tags HSK2, HSK::2, HSK::HSK2, Niveau::HSK2, Level::HSK2, 等级::HSK2, 级别::HSK2 sont reconnus comme niveaux. Les alias d'un niveau sont combinés par OU. Un tag groupé comme HSK7–9 ne permet pas de déduire le niveau individuel et n'est pas automatiquement ventilé. Les cartes sans niveau explicite ne correspondent pas aux comparaisons HSK. Les autres axes proviennent des tags hiérarchiques, par exemple Thème::Nourriture, Grammaire::Nom. Si un critère disparaît, le paquet ne sélectionne pas toutes les cartes par défaut. Les tags sont ajoutés aux notes via les outils natifs.

### Compatibilité et révision

Le menu Paquets techniques conserve l'accès aux paquets physiques nécessaires au backend Anki, aux imports, aux réglages natifs et aux sessions filtrées. Le choix du mode est mémorisé par profil. Les définitions dynamiques sont enregistrées localement dans les préférences du profil, pas dans la collection ni dans AnkiWeb. Les anciens favoris prototypes restent stockés séparément ; aucune migration automatique de ces données expérimentales.

Réviser : choisir dues, nouvelles ou les deux, puis une session de 20, 50 ou 100 cartes ou les paramètres avancés. La session rapide crée un paquet filtré natif temporaire, avec nom unique et replanification activée. Elle peut dépasser les quotas quotidiens classiques. Les cartes suspendues, enfouies ou déjà dans un paquet filtré sont exclues des compteurs éligibles. Vider ou supprimer le paquet filtré depuis les paquets techniques pour rendre les cartes à leur paquet d'origine si nécessaire. Les sessions ne sont pas supprimées automatiquement. FSRS et le schéma de collection restent inchangés. La synchronisation des définitions dynamiques et une gestion automatique du cycle de vie des sessions restent à développer.

## Compilation et validation

```sh
git submodule update --init --recursive
./gradlew :AnkiDroid:assemblePlayDebug
./gradlew :AnkiDroid:testPlayDebugUnitTest --tests 'com.ichi2.anki.categories.*' --tests 'com.ichi2.anki.DeckPickerInsetsTest'
```

Sous Windows, utiliser gradlew.bat. L'APK est dans AnkiDroid/build/outputs/apk/. Ne tester que sur une collection séparée, sans synchronisation de production.

Le workflow Categories prototype Android build (Actions, branche categories-v0.1) publie categories-debug-apk-experimental après compilation et categories-debug-apk après tests ciblés. Ces artefacts ne sont pas des versions de production.

- 0.2 : compilation Kotlin réussie dans la suite native Ubuntu ; 4 705 tests exécutés, 1 échec d'insets et 103 ignorés. Workflow APK échoué à l'installation du SDK.
- 0.3 : assemblePlayDebug a réussi ; compilation du nouveau test et formatage à corriger.
- 0.4 : validation interrompue par les commits suivants.
- 0.5 : échec de compilePlayDebugKotlin sur lifecycleScope.launch dans CategoryHomePanel.
- 0.6 : retour à la liste de paquets, persistance des définitions, éditeur et recherche dynamique ; remplace l'appel coroutine en échec par le helper natif launchCatchingTask. Tests ajoutés pour chevauchement, nouvelles cartes, retaguage, modification/suppression, intervalles HSK et critères initialement vides. Compilation et tests de cette version restent à confirmer.

Le rendu visuel réel, les flux d'ajout de cartes, l'accessibilité, les préférences lors de la rotation et la révision FSRS sur téléphone/tablette doivent encore être validés. Ne pas fusionner main avant validation.
