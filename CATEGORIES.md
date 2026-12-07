# AnkiDroid Catégories — prototype 0.1

Modification indépendante non officielle d'AnkiDroid, sous GPL-3.0-or-later.
Base amont : 292fe1c6df8d1ccd2f1e0532b566ef4217423985.

## Utilisation

Dans le navigateur de cartes, ajouter des étiquettes comme `Niveau::HSK4`, `Thème::Cuisine`, `Grammaire::Verbe`. Les étiquettes plates HSK4 sont également reconnues. Ouvrir le menu Catégories depuis l'écran des paquets. Choisir les axes dans l'ordre souhaité, naviguer dans les intersections non vides et ouvrir le navigateur de cartes ou le constructeur natif de paquet filtré. Les vues ne dupliquent pas les cartes.

## Limites

Prototype par dialogues, pas encore une arborescence permanente sur l'accueil. Les préférences ne sont pas encore mémorisées. Les catégories sont créées avec les outils d'étiquettes existants. Les comptes sont des totaux de cartes, pas des nombres de révisions dues ; les groupes peuvent se chevaucher.
Le constructeur de paquet filtré déplace temporairement les cartes. Vérifier la replanification, la limite et le second filtre avant validation. Les cartes suspendues, enfouies ou déjà dans un autre paquet filtré peuvent être exclues. FSRS et le schéma de collection restent inchangés.

## Compilation et validation

Suivre la documentation de développement amont (https://github.com/ankidroid/Anki-Android/wiki/Contributing), initialiser les sous-modules, puis lancer :

```sh
git submodule update --init --recursive
./gradlew :AnkiDroid:assemblePlayDebug
```

Sous Windows, utiliser gradlew.bat. L'APK se trouve dans AnkiDroid/build/outputs/apk/. Le build debug a un identifiant distinct de la version stable, mais peut entrer en conflit avec un autre build debug. Ne tester que sur une collection séparée, sans synchronisation de production.

Le moteur Kotlin autonome a été testé dans le prototype local. L'intégration Android n'a pas encore été compilée ni validée. Tester l'ordre croisé, les chevauchements, les intersections vides, la rotation, les grandes collections, et la progression lors de révisions filtrées. Ne pas fusionner dans main avant validation. 

## Suite prévue

1. Compilation et tests Android.
2. Vue permanente sur l'accueil, avec modes Paquets et Catégories.
3. Choix des axes et ordre mémorisés par profil.
4. Gestion des catégories dans une interface dédiée et performances.
5. Validation des révisions et de la synchronisation, puis APK indépendant.
