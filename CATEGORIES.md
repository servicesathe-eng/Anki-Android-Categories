# AnkiDroid Catégories — prototype 0.7

Modification indépendante non officielle d'AnkiDroid, sous GPL-3.0-or-later.
Base amont : 292fe1c6df8d1ccd2f1e0532b566ef4217423985.

## Principe

L'accueil est une liste de paquets personnalisés, en réutilisant le layout original item_deck.xml et les couleurs natives des compteurs. Chaque paquet possède un identifiant stable, un nom et des couches de critères. Il ne contient pas de liste de cartes. La collection Anki reste la source de vérité : les mêmes cartes peuvent correspondre à plusieurs paquets, sans copie ni nouvel historique FSRS.

### Création et édition

Le bouton Ajouter un paquet et l'action native de création ouvrent l'éditeur de règles. Un nouveau paquet commence avec zéro couche. Ajouter autant de critères que souhaité, y compris plusieurs couches sur un même axe. Pour HSK 1 à 9 uniquement : Uniquement, Au moins, Au plus, bornes inclusives. Les autres axes utilisent des valeurs exactes. Les alternatives HSK sont combinées par OU, les couches par ET. Deux couches HSK permettent notamment un intervalle fermé (au moins 2 et au plus 4).

Choisir des tags existants ou saisir un nouveau critère personnalisé (par exemple Thème / Nourriture), même si aucune carte ne correspond encore. Les espaces dans un tag personnalisé sont remplacés par des underscores. Une prévisualisation indique le total correspondant. Appuyer sur une couche pour modifier, monter, descendre ou retirer. Le paquet n'est créé ou modifié qu'après Enregistrer. Enregistrer zéro couche inclut toute la collection, avec confirmation explicite.

Appui simple sur un paquet : choix de la session de révision ; appui long ou sur les compteurs : réviser, parcourir, modifier les critères, supprimer la définition. Supprimer une définition ne supprime aucune carte, note ou historique. Les noms identiques (sans distinction de casse) sont refusés. Les cartes importées ou retaguées rejoignent automatiquement les paquets correspondants après actualisation. Les compteurs de nouvelles cartes, apprentissage dû et révision due sont calculés avant limites quotidiennes du planificateur ; ils peuvent se recouper entre paquets. Un instantané partagé des identifiants éligibles évite de répéter trois recherches d'état par paquet. La recherche native de noms filtre désormais aussi les decks dynamiques.

### Étiquettes

Les tags HSK2, HSK::2, HSK::HSK2, Niveau::HSK2, Level::HSK2, 等级::HSK2, 级别::HSK2 sont reconnus comme niveaux. Les alias d'un niveau sont combinés par OU. Un tag groupé comme HSK7–9 ne permet pas de déduire le niveau individuel et n'est pas automatiquement ventilé. Les cartes sans niveau explicite ne correspondent pas aux comparaisons HSK. Les autres axes proviennent des tags hiérarchiques, par exemple Thème::Nourriture, Grammaire::Nom. Si un critère disparaît, le paquet ne sélectionne pas toutes les cartes par défaut. Les tags sont ajoutés aux notes via les outils natifs ou le nouveau bouton Caractéristiques de la carte.

### Caractéristiques des cartes et catalogue

L'éditeur de notes conserve ses champs et son bouton d'étiquettes natifs. Un nouveau bouton Caractéristiques de la carte permet de choisir HSK 1 à 9 (ou aucun), puis d'ajouter ou retirer les autres caractéristiques. Choisir un nouveau HSK remplace les anciennes étiquettes de niveau reconnues et conserve les tags sans rapport avec le niveau. Les modifications restent dans le brouillon de note : appliquer puis enregistrer avec l'éditeur natif. Annuler l'éditeur de note n'écrit pas ces modifications dans la collection.

Le menu Catalogue des catégories permet de définir des valeurs même sans carte correspondante. Les valeurs existantes dans les notes et les définitions de paquets sont également proposées dans l'éditeur de deck et de note. Retirer une suggestion du catalogue ne supprime ni tags réels, ni règles de paquets, ni cartes ; la modification globale des tags reste dans les outils natifs. Une valeur encore utilisée continue donc d'être proposée.

### Sauvegarde des configurations

Le menu Sauvegarde des configurations copie explicitement un JSON versionné contenant les règles des decks et suggestions du catalogue. On peut le coller sur un autre appareil. L'import fusionne sans écraser les définitions existantes et refuse les conflits de nom ou d'identifiant. Aucune carte, aucun historique de révision, média ou identifiant de compte n'est exporté. Il faut toujours utiliser les mécanismes Anki pour les sauvegardes et synchronisations de la collection. Ce transfert est manuel et ne constitue pas une synchronisation automatique.

### Compatibilité et révision

Le menu Paquets techniques conserve l'accès aux paquets physiques nécessaires au backend Anki, aux imports, aux réglages natifs et aux sessions filtrées. Le choix du mode est mémorisé par profil. Les définitions dynamiques sont enregistrées localement dans les préférences du profil, pas dans la collection ni dans AnkiWeb ; un transfert manuel de configuration est disponible. Les anciens favoris prototypes restent stockés séparément ; aucune migration automatique de ces données expérimentales.

Réviser : choisir dues, nouvelles ou les deux, puis une session de 20, 50 ou 100 cartes ou les paramètres avancés. La session rapide crée un paquet filtré natif temporaire, avec nom unique et replanification activée. Elle peut dépasser les quotas quotidiens classiques. Les cartes suspendues, enfouies ou déjà dans un paquet filtré sont exclues des compteurs éligibles. Le retour du reviewer déclenche le nettoyage du paquet de session appartenant à l'application : vérification de son identifiant, de son nom et de sa nature filtrée, retour des cartes à leur paquet d'origine, puis suppression uniquement si vide et sans enfant. En cas d'interruption, le menu Récupérer une session permet de relancer le nettoyage. Un paquet renommé ou remplacé est laissé intact. Les réglages avancés natifs restent manuels. Les étapes d'apprentissage utilisent le comportement natif des paquets filtrés ; la validation de la progression et de la reprise est requise. FSRS et le schéma de collection restent inchangés. La synchronisation automatique des définitions dynamiques reste à développer.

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

- 0.7 : éditeur de caractéristiques, catalogue persistant, sauvegarde JSON, nettoyage automatique des sessions rapides et récupération manuelle, compteurs mutualisés, recherche de noms et tests d'intégration supplémentaires. Le build 0.6 a été annulé par les nouveaux commits avant la fin. Vérification statique des ressources FR/EN effectuée ; compilation et tests de 0.7 encore à confirmer.

Le rendu visuel réel, les flux d'ajout de cartes, l'accessibilité, les préférences lors de la rotation, les sessions interrompues et la révision FSRS sur téléphone/tablette doivent encore être validés. Le debug utilise l'identifiant amont distinct de la version stable, mais un identifiant/signature propre de production n'est pas encore configuré. Ne pas fusionner main avant validation.
