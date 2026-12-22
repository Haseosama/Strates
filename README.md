# Strates

Tous tes échanges dans une seule pile de cartes : messages, réseaux, e-mails et appels, du plus récent au plus ancien. Une version actuelle de l'idée de Timescape (Sony Ericsson Xperia X10, 2010), réécrite de zéro, sans code ni visuel de Sony. Projet indépendant, non affilié à Sony.

<p><img src="docs/fil.png" width="24%" alt="Le fil"> <img src="docs/photo.png" width="24%" alt="Une carte avec photo"> <img src="docs/personne.png" width="24%" alt="Historique d'une personne"> <img src="docs/reglages.png" width="24%" alt="Réglages"></p>

## Installer

1. Télécharge [`apk/Strates-1.3.apk`](apk/Strates-1.3.apk) sur le téléphone et ouvre-le (Android 8 ou plus récent).
2. Dans Strates, touche **Donner accès aux notifications**.
3. Si Android affiche « Paramètre restreint » : infos de l'appli → menu ⋮ → **Autoriser les paramètres restreints**, puis recommence l'étape 2.
4. Facultatif : ajoute les appels et les SMS dans les réglages.
5. Sur Xiaomi (HyperOS) : active le **démarrage automatique** et mets la batterie sur **Aucune restriction**, sinon le système coupe l'écoute.

## Utiliser

- Glisse vers le bas pour remonter dans le temps, vers le haut pour revenir.
- Glisse à gauche ou à droite pour changer de filtre.
- Fais glisser le doigt sur la frise de droite pour sauter à un jour.
- Touche la carte de devant pour la lire en entier ou répondre.
- **Historique** réunit tout ce que tu as échangé avec une personne, toutes applis confondues.
- Les cartes sont en verre translucide ; « Pleines » dans les réglages les rend opaques, plus lisibles et plus légères pour le téléphone.
- La couleur d'une carte est celle du ciel à l'heure où elle est arrivée.

## Instagram et Facebook sans notification : Strates Relais

[`apk/StratesRelais-1.0.apk`](apk/StratesRelais-1.0.apk) est une deuxième appli, facultative. Elle lit tes publications et leurs commentaires avec les API officielles de Meta, toutes les 30 minutes environ, et les dépose dans Strates. Installe Strates d'abord.

**Instagram** (compte créateur ou entreprise, public)
1. Sur [developers.facebook.com/apps](https://developers.facebook.com/apps/), crée une appli avec le cas d'usage « Manage messaging & content on Instagram ».
2. Ouvre **API setup with Instagram login** (pas « Unified » ni « Facebook login »).
3. Dans « Generate access tokens », ajoute ton compte, puis **Generate token**.
4. Colle le jeton dans Strates Relais. Il vaut 60 jours et se prolonge tout seul tant que l'appli tourne.

**Page Facebook** (une Page que tu gères ; Meta n'ouvre pas les profils personnels)
1. Dans l'[explorateur d'API](https://developers.facebook.com/tools/explorer/), crée un jeton utilisateur avec `pages_show_list`, `pages_read_engagement` et `pages_read_user_content`, en cochant ta Page.
2. Échange-le contre un jeton longue durée ([documentation](https://developers.facebook.com/docs/facebook-login/guides/access-tokens/get-long-lived/)), sinon il expire en quelques heures.
3. Colle-le dans Strates Relais.

Un jeton donne accès à ton compte : ne le publie pas et ne l'envoie à personne. Le fil des comptes que tu suis n'est pas accessible.

## Limites

- L'historique des applis commence à l'installation : seuls les SMS et les appels sont repris du passé.
- Tes messages envoyés depuis une autre appli n'apparaissent que si elle les met dans sa notification.
- On peut répondre tant que l'appli d'origine accepte la réponse depuis sa notification.
- Une personne est reconnue par son nom : « Léa » et « Léa Martin » font deux historiques.
- Android masque les codes de sécurité aux applis comme celle-ci.

## Confidentialité

Strates ne demande pas la permission Internet. Strates Relais, si tu l'installes, va sur Internet mais ne lit ni messages, ni notifications, ni contacts : elle peut seulement déposer des cartes dans Strates. Ses jetons sont chiffrés sur le téléphone. L'historique reste dans son dossier privé et n'est pas sauvegardé dans le cloud.

## Compiler

`./build.sh` sous Ubuntu ou Debian ; les paquets nécessaires sont listés en tête du script. Place d'abord `strates.keystore` à la racine pour que la mise à jour s'installe par-dessus la version existante. **Ne publie jamais ce fichier.**

`python3 tools/apercu.py` teste l'interface dans Chromium (Playwright) et refait les captures. `tests/lancer.sh` teste la lecture des réponses de Meta.

| Fichier | Rôle |
|---|---|
| `Capture.java` | écoute et tri des notifications, réponses |
| `Phone.java` | journal d'appels et SMS |
| `Store.java` | base locale et images |
| `MainActivity.java` | fenêtre et pont vers l'interface |
| `Feed.java` | dépôt des cartes de Strates Relais |
| `relais/` | Strates Relais |
| `app/assets/` | interface (HTML, CSS, JavaScript) |

Police : Bricolage Grotesque, licence SIL OFL (`app/assets/OFL-Bricolage-Grotesque.txt`).
